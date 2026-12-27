package com.example.granularreport.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.granularreport.ui.theme.*

object DesignTokens {
    val radiusSmall = 10.dp
    val radiusMedium = 14.dp
    val radiusLarge = 20.dp
    val spacingSm = 8.dp
    val spacingMd = 12.dp
    val spacingLg = 16.dp
    /** Every control is at least this tall, so it can be hit without looking. */
    val touch = 48.dp
}

enum class ButtonTier { PRIMARY, SECONDARY, GHOST, DANGER }

@Composable
fun ProButton(
    label: String,
    modifier: Modifier = Modifier,
    tier: ButtonTier = ButtonTier.SECONDARY,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val container = when (tier) {
        ButtonTier.PRIMARY -> Accent
        ButtonTier.GHOST -> Color.Transparent
        else -> SurfaceMid
    }
    val content = when (tier) {
        ButtonTier.PRIMARY -> OnAccent
        ButtonTier.DANGER -> ErrorRed
        ButtonTier.GHOST -> Accent
        else -> TextPrimary
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = DesignTokens.touch),
        shape = RoundedCornerShape(DesignTokens.radiusMedium),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = SurfaceDark,
            disabledContentColor = TextMuted.copy(alpha = .55f)
        )
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A square, 48 dp icon button. [description] is what a screen reader says. */
@Composable
fun IconAction(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = TextSecondary,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier.size(DesignTokens.touch)) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (enabled) tint else TextMuted.copy(alpha = .35f),
            modifier = Modifier.size(22.dp)
        )
    }
}

/** One choice out of a few: a single track with the chosen segment raised. */
@Composable
fun Segmented(
    options: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    role: Role = Role.RadioButton,
    onSelected: (Int) -> Unit
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(DesignTokens.touch)
            .clip(RoundedCornerShape(DesignTokens.radiusMedium))
            .background(SurfaceDark)
            .padding(4.dp)
            .selectableGroup()
    ) {
        options.forEachIndexed { index, label ->
            val active = index == selected
            val background by animateColorAsState(if (active) SurfaceLight else Color.Transparent, label = "segment")
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(DesignTokens.radiusSmall))
                    .background(background)
                    .selectable(selected = active, role = role) { onSelected(index) }
                    .padding(horizontal = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = if (active) TextPrimary else TextMuted,
                    fontSize = 16.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, hint: String? = null) {
    Column(modifier.padding(top = 14.dp, bottom = 2.dp)) {
        Text(text, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
        if (hint != null) Text(hint, color = TextMuted, fontSize = 16.sp, lineHeight = 19.sp)
    }
}
