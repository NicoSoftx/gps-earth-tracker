package com.gpsearthtracker.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val SkyAccent = Color(0xFF38BDF8)
val EmeraldAccent = Color(0xFF10B981)
val AmberAccent = Color(0xFFF59E0B)
val CoralError = Color(0xFFF43F5E)
val DeepSlateBg = Color(0xFF09131B)
val CardSlateSurface = Color(0xFF11212E)
val CardSlateElevated = Color(0xFF172C3D)
val BorderSlate = Color(0xFF233E54)
val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)

private val TelemetryColorScheme = darkColorScheme(
    primary = SkyAccent,
    onPrimary = Color(0xFF041C2A),
    primaryContainer = Color(0xFF0E3A54),
    onPrimaryContainer = Color(0xFFD0F0FF),
    secondary = EmeraldAccent,
    onSecondary = Color(0xFF032318),
    secondaryContainer = Color(0xFF0D3B2B),
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = AmberAccent,
    background = DeepSlateBg,
    onBackground = TextPrimary,
    surface = CardSlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = CardSlateElevated,
    onSurfaceVariant = TextSecondary,
    outline = BorderSlate,
    error = CoralError,
    onError = Color.White
)

@Composable
fun GpsEarthTrackerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TelemetryColorScheme,
        content = content
    )
}
