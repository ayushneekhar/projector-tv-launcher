package com.neekhar.projectortvlauncher.core.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neekhar.projectortvlauncher.core.theme.ArcColors

/**
 * tvOS 26-inspired vertical specular edge brush — brighter along the top edge,
 * receding softly toward the bottom, avoiding harsh flat rings or neon halos.
 */
fun specularBorderBrush(focused: Boolean, accentTint: Color? = null): Brush {
    val top = when {
        accentTint != null && focused -> accentTint.copy(alpha = 0.75f)
        focused -> ArcColors.specularTop
        else -> ArcColors.specularSubtleTop
    }
    val bottom = when {
        accentTint != null && focused -> accentTint.copy(alpha = 0.25f)
        focused -> ArcColors.specularBottom
        else -> ArcColors.specularSubtleBottom
    }
    return Brush.verticalGradient(colors = listOf(top, bottom))
}

fun glassCapsuleSurface(
    shape: Shape,
    fillColor: Color = ArcColors.glassDock,
    borderWidth: Dp = 1.dp,
    focused: Boolean = false,
): Modifier = Modifier
    .clip(shape)
    .background(fillColor)
    .border(
        width = borderWidth,
        brush = specularBorderBrush(focused = focused),
        shape = shape,
    )

enum class GlassButtonTone {
    NEUTRAL,
    PRIMARY,
    DANGER,
}

/**
 * Tactile tvOS-style pill/rounded button used in Control Center, Context Menu, and Modals.
 */
@Composable
fun GlassActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    trailingText: String? = null,
    tone: GlassButtonTone = GlassButtonTone.NEUTRAL,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (focused && enabled) 1.035f else 1.0f,
        animationSpec = spring(
            dampingRatio = 0.74f,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "glassBtnScale",
    )

    val shape = RoundedCornerShape(14.dp)
    val bgColor = when {
        !enabled -> ArcColors.surface.copy(alpha = 0.55f)
        focused && tone == GlassButtonTone.PRIMARY -> ArcColors.accent
        focused && tone == GlassButtonTone.DANGER -> ArcColors.danger
        focused -> ArcColors.textPrimary
        tone == GlassButtonTone.PRIMARY -> ArcColors.accentSoft
        tone == GlassButtonTone.DANGER -> ArcColors.dangerSoft
        else -> ArcColors.surfaceRaised.copy(alpha = 0.85f)
    }
    val fgColor = when {
        !enabled -> ArcColors.textFaint
        focused && tone == GlassButtonTone.PRIMARY -> ArcColors.onAccent
        focused && tone == GlassButtonTone.DANGER -> ArcColors.canvas
        focused -> ArcColors.canvas
        tone == GlassButtonTone.PRIMARY -> ArcColors.accent
        tone == GlassButtonTone.DANGER -> ArcColors.danger
        else -> ArcColors.textPrimary
    }
    val subColor = when {
        !enabled -> ArcColors.textFaint
        focused -> fgColor.copy(alpha = 0.72f)
        else -> ArcColors.textSecondary
    }

    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (focused) 1.dp else 0.75.dp,
                brush = specularBorderBrush(focused = focused),
                shape = shape,
            )
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(19.dp),
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = fgColor,
                fontSize = 14.5.sp,
                fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = subColor,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!trailingText.isNullOrBlank()) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = trailingText,
                color = subColor,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

/**
 * Compact quick-control tile for the tvOS Control Center drawer.
 * Supports both square 2-column tiles ([horizontal] = false) and full-width tiles ([horizontal] = true).
 */
@Composable
fun ControlCenterQuickTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    horizontal: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (focused) (if (horizontal) 1.035f else 1.055f) else 1.0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 460f,
        ),
        label = "ccTileScale",
    )

    val shape = RoundedCornerShape(16.dp)
    val bgColor = when {
        focused -> ArcColors.textPrimary
        active -> ArcColors.surfaceRaised
        else -> ArcColors.surface.copy(alpha = 0.92f)
    }
    val titleColor = if (focused) ArcColors.canvas else ArcColors.textPrimary
    val subColor = if (focused) ArcColors.canvas.copy(alpha = 0.68f) else ArcColors.textSecondary
    val iconCircleBg = when {
        focused && active -> ArcColors.accent
        focused -> ArcColors.canvas.copy(alpha = 0.12f)
        active -> ArcColors.accentSoft
        else -> Color.White.copy(alpha = 0.08f)
    }
    val iconTint = when {
        focused && active -> ArcColors.onAccent
        focused -> ArcColors.canvas
        active -> ArcColors.accent
        else -> ArcColors.textPrimary
    }

    val tileModifier = modifier
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clip(shape)
        .background(bgColor)
        .border(
            width = if (focused) 1.25.dp else 0.75.dp,
            brush = specularBorderBrush(focused = focused),
            shape = shape,
        )
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        )
        .padding(14.dp)

    if (horizontal) {
        Row(
            modifier = tileModifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(iconCircleBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = titleColor,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    color = subColor,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    } else {
        Column(
            modifier = tileModifier,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(iconCircleBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Column {
                Text(
                    text = title,
                    color = titleColor,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    color = subColor,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Simple horizontal hairline divider for glass overlays.
 */
@Composable
fun GlassDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Color.White.copy(alpha = 0.08f)),
    )
}
