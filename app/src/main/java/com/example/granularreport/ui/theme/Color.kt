package com.example.granularreport.ui.theme

import androidx.compose.ui.graphics.Color

// Neutral graphite surfaces, one amber accent, red only for recording and errors.
val Ink             = Color(0xFF131416)
val SurfaceDark     = Color(0xFF1D1F22)
val SurfaceMid      = Color(0xFF282B2F)
val SurfaceLight    = Color(0xFF383C42)
val BorderColor     = Color(0xFF4A4F56)

val Accent          = Color(0xFFFFC145)
val AccentBright    = Color(0xFFFFD98A)
val OnAccent        = Color(0xFF231A05)

val TextPrimary     = Color(0xFFF4F2EE)
val TextSecondary   = Color(0xFFC3C6CA)
val TextMuted       = Color(0xFF969BA2)

val RecordRed       = Color(0xFFFF5A52)
val ErrorRed        = Color(0xFFFF8A84)

/** One colour per voice, used for the grains drawn over the waveform. */
val VoiceColors = listOf(Accent, Color(0xFF7CC7FF), Color(0xFF93E08F), Color(0xFFFF9DB5))
