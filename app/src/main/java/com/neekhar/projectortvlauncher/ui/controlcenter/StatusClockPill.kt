package com.neekhar.projectortvlauncher.ui.controlcenter

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neekhar.projectortvlauncher.core.theme.ArcColors
import com.neekhar.projectortvlauncher.core.theme.TabularNumStyle
import com.neekhar.projectortvlauncher.core.ui.specularBorderBrush
import com.neekhar.projectortvlauncher.data.system.SystemStatus

/**
 * Minimal top-right translucent Clock + Wi-Fi + Bluetooth pill.
 * Focusing and clicking opens the tvOS-style right-side Control Center drawer.
 */
@Composable
fun StatusClockPill(
    status: SystemStatus,
    hasUpdateAvailable: Boolean,
    focusRequester: FocusRequester,
    downFocusRequester: FocusRequester?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.06f else 1.0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 460f,
        ),
        label = "statusPillScale",
    )
    val pillShape = remember { RoundedCornerShape(999.dp) }
    val bgColor = if (focused) ArcColors.textPrimary else ArcColors.glassPill
    val contentColor = if (focused) ArcColors.canvas else ArcColors.textPrimary
    val mutedColor = if (focused) ArcColors.canvas.copy(alpha = 0.65f) else ArcColors.textSecondary

    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                shadowElevation = if (focused) 14f else 0f
                shape = pillShape
                clip = false
            }
            .clip(pillShape)
            .background(bgColor)
            .border(
                width = if (focused) 1.25.dp else 0.85.dp,
                brush = specularBorderBrush(focused = focused),
                shape = pillShape,
            )
            .focusRequester(focusRequester)
            .focusProperties {
                if (downFocusRequester != null) {
                    down = downFocusRequester
                }
            }
            .focusable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 15.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (hasUpdateAvailable) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (focused) ArcColors.canvas else ArcColors.accent),
            )
        }

        Icon(
            imageVector = if (status.isBluetoothAudioConnected) {
                Icons.Rounded.BluetoothAudio
            } else {
                Icons.Rounded.Bluetooth
            },
            contentDescription = "Bluetooth",
            tint = when {
                focused -> contentColor
                status.isBluetoothAudioConnected -> ArcColors.accent
                else -> mutedColor.copy(alpha = 0.65f)
            },
            modifier = Modifier.size(15.dp),
        )

        Icon(
            imageVector = when {
                !status.isNetworkConnected -> Icons.Rounded.WifiOff
                status.isEthernet -> Icons.Rounded.SettingsEthernet
                else -> Icons.Rounded.Wifi
            },
            contentDescription = status.networkLabel,
            tint = when {
                focused -> contentColor
                !status.isNetworkConnected -> ArcColors.danger
                else -> contentColor.copy(alpha = 0.9f)
            },
            modifier = Modifier.size(15.dp),
        )

        Text(
            text = status.timeText.ifBlank { "--:--" },
            color = contentColor,
            style = TabularNumStyle.copy(
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp,
            ),
        )
    }
}
