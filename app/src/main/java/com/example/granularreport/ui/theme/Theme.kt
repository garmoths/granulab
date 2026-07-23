package com.example.granularreport.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary          = NeonCyan,
    onPrimary        = DeepBlack,
    primaryContainer = NeonPurple,
    secondary        = NeonPink,
    background       = DeepBlack,
    surface          = SurfaceDark,
    onBackground     = TextPrimary,
    onSurface        = TextPrimary,
    outline          = BorderColor
)

@Composable
fun GranularReportTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography,
        content = content
    )
}
