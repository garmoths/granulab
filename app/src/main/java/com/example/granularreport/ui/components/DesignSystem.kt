package com.example.granularreport.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.granularreport.ui.theme.*

// ═══════════════════════════════════════════════════════════════════
// DESIGN SYSTEM - Consistent spacing, radius, elevation
// ═══════════════════════════════════════════════════════════════════

object DesignTokens {
    val radiusSmall = 4.dp
    val radiusMedium = 8.dp
    val radiusLarge = 12.dp
    val spacingXs = 4.dp
    val spacingSm = 8.dp
    val spacingMd = 12.dp
    val spacingLg = 16.dp
    val spacingXl = 24.dp
    val cardElevation = 6.dp
    val buttonHeight = 42.dp
    val buttonHeightSmall = 36.dp
}

// ═══════════════════════════════════════════════════════════════════
// GLOW CARD - Surface with neon glow shadow
// ═══════════════════════════════════════════════════════════════════

@Composable
fun GlowCard(
    modifier: Modifier = Modifier,
    glowColor: Color = NeonCyan,
    glowEnabled: Boolean = false,
    borderColor: Color = BorderColor,
    content: @Composable ColumnScope.() -> Unit
) {
    val animatedGlow by animateFloatAsState(
        targetValue = if (glowEnabled) 0.35f else 0f,
        animationSpec = tween(300),
        label = "cardGlow"
    )
    val animatedBorder by animateColorAsState(
        targetValue = if (glowEnabled) glowColor.copy(alpha = 0.6f) else borderColor,
        animationSpec = tween(250),
        label = "cardBorder"
    )

    Surface(
        modifier = modifier
            .drawBehind {
                if (animatedGlow > 0f) {
                    // Outer glow shadow
                    drawRoundRect(
                        color = glowColor.copy(alpha = animatedGlow * 0.3f),
                        cornerRadius = CornerRadius(DesignTokens.radiusMedium.toPx()),
                        size = size,
                        style = Stroke(width = 3.dp.toPx())
                    )
                    // Inner subtle fill glow
                    drawRoundRect(
                        color = glowColor.copy(alpha = animatedGlow * 0.05f),
                        cornerRadius = CornerRadius(DesignTokens.radiusMedium.toPx()),
                        size = size
                    )
                }
            },
        color = SurfaceDark.copy(alpha = 0.95f),
        shape = RoundedCornerShape(DesignTokens.radiusMedium),
        border = BorderStroke(1.dp, animatedBorder),
        shadowElevation = if (glowEnabled) DesignTokens.cardElevation else 2.dp
    ) {
        Column(
            modifier = Modifier.padding(DesignTokens.spacingMd),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.spacingSm),
            content = content
        )
    }
}

// ═══════════════════════════════════════════════════════════════════
// BUTTONS - Primary / Secondary / Ghost hierarchy
// ═══════════════════════════════════════════════════════════════════

enum class ButtonTier { PRIMARY, SECONDARY, GHOST, DANGER }

@Composable
fun ProButton(
    label: String,
    modifier: Modifier = Modifier,
    tier: ButtonTier = ButtonTier.SECONDARY,
    enabled: Boolean = true,
    active: Boolean = false,
    onClick: () -> Unit
) {
    val containerColor by animateColorAsState(
        targetValue = when {
            !enabled -> SurfaceMid.copy(alpha = 0.4f)
            active && tier == ButtonTier.PRIMARY -> NeonCyan
            active -> NeonCyan.copy(alpha = 0.15f)
            tier == ButtonTier.PRIMARY -> NeonCyan.copy(alpha = 0.12f)
            tier == ButtonTier.DANGER -> ErrorRed.copy(alpha = 0.08f)
            tier == ButtonTier.GHOST -> Color.Transparent
            else -> SurfaceMid.copy(alpha = 0.7f)
        },
        animationSpec = tween(200),
        label = "btnContainer"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            !enabled -> TextMuted.copy(alpha = 0.5f)
            active && tier == ButtonTier.PRIMARY -> DeepBlack
            tier == ButtonTier.PRIMARY -> NeonCyan
            tier == ButtonTier.DANGER -> ErrorRed
            active -> NeonCyanBright
            else -> TextPrimary
        },
        animationSpec = tween(200),
        label = "btnContent"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> BorderColor.copy(alpha = 0.3f)
            active -> NeonCyan.copy(alpha = 0.7f)
            tier == ButtonTier.PRIMARY -> NeonCyan.copy(alpha = 0.4f)
            tier == ButtonTier.DANGER -> ErrorRed.copy(alpha = 0.4f)
            tier == ButtonTier.GHOST -> Color.Transparent
            else -> BorderColor.copy(alpha = 0.6f)
        },
        animationSpec = tween(200),
        label = "btnBorder"
    )

    val height = if (tier == ButtonTier.GHOST) DesignTokens.buttonHeightSmall else DesignTokens.buttonHeight

    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = height)
            .then(
                if (active || tier == ButtonTier.PRIMARY)
                    Modifier.neonPulse(NeonCyan, enabled = enabled && active, cornerRadius = DesignTokens.radiusSmall)
                else Modifier
            )
            .pressScale(enabled = enabled),
        shape = RoundedCornerShape(DesignTokens.radiusSmall),
        border = BorderStroke(1.dp, borderColor),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor,
            disabledContentColor = contentColor
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 2.dp,
            pressedElevation = 0.dp
        )
    ) {
        Text(
            label,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            maxLines = 1
        )
    }
}

// ═══════════════════════════════════════════════════════════════════
// VALUE BADGE - Pill-shaped value display with animated color
// ═══════════════════════════════════════════════════════════════════

@Composable
fun ValueBadge(
    value: String,
    modifier: Modifier = Modifier,
    accentColor: Color = NeonCyan,
    isActive: Boolean = false
) {
    val bgAlpha by animateFloatAsState(
        targetValue = if (isActive) 0.15f else 0.08f,
        animationSpec = tween(300),
        label = "badgeBg"
    )
    val textColor by animateColorAsState(
        targetValue = if (isActive) accentColor else TextSecondary,
        animationSpec = tween(200),
        label = "badgeText"
    )

    Box(
        modifier = modifier
            .background(
                accentColor.copy(alpha = bgAlpha),
                RoundedCornerShape(DesignTokens.radiusSmall)
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            value,
            color = textColor,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

// ═══════════════════════════════════════════════════════════════════
// SECTION HEADER - With gradient accent bar
// ═══════════════════════════════════════════════════════════════════

@Composable
fun GradientAccentBar(
    color: Color = NeonCyan,
    isActive: Boolean = true,
    modifier: Modifier = Modifier
) {
    val alpha by animateFloatAsState(
        targetValue = if (isActive) 1f else 0.3f,
        animationSpec = tween(300),
        label = "accentBarAlpha"
    )
    Box(
        modifier
            .width(3.dp)
            .height(20.dp)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        color.copy(alpha = alpha),
                        color.copy(alpha = alpha * 0.3f)
                    )
                ),
                shape = RoundedCornerShape(1.5.dp)
            )
    )
}

// ═══════════════════════════════════════════════════════════════════
// GRADIENT HEADER BACKGROUND
// ═══════════════════════════════════════════════════════════════════

fun Modifier.gradientHeaderBg(color: Color = NeonCyan, alpha: Float = 0.04f): Modifier =
    this.background(
        brush = Brush.horizontalGradient(
            colors = listOf(
                color.copy(alpha = alpha),
                Color.Transparent
            )
        ),
        shape = RoundedCornerShape(topStart = DesignTokens.radiusMedium, topEnd = DesignTokens.radiusMedium)
    )
