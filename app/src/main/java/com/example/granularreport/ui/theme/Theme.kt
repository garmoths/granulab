package com.example.granularreport.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary          = Accent,
    onPrimary        = OnAccent,
    primaryContainer = SurfaceLight,
    secondary        = AccentBright,
    background       = Ink,
    surface          = SurfaceDark,
    surfaceVariant   = SurfaceMid,
    onBackground     = TextPrimary,
    onSurface        = TextPrimary,
    onSurfaceVariant = TextSecondary,
    outline          = BorderColor,
    error            = ErrorRed
)

@Composable
fun GranularReportTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColorScheme, typography = Typography, content = content)
}
