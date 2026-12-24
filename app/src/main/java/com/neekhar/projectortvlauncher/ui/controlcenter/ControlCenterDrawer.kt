package com.neekhar.projectortvlauncher.ui.controlcenter

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neekhar.projectortvlauncher.BuildConfig
import com.neekhar.projectortvlauncher.core.storage.JellyfinConnection
import com.neekhar.projectortvlauncher.core.theme.ArcColors
import com.neekhar.projectortvlauncher.core.theme.ArcMetrics
import com.neekhar.projectortvlauncher.core.theme.TabularNumStyle
import com.neekhar.projectortvlauncher.core.ui.ControlCenterQuickTile
import com.neekhar.projectortvlauncher.core.ui.GlassActionButton
import com.neekhar.projectortvlauncher.core.ui.GlassButtonTone
import com.neekhar.projectortvlauncher.core.ui.GlassDivider
import com.neekhar.projectortvlauncher.core.ui.RequestInitialFocus
import com.neekhar.projectortvlauncher.core.ui.specularBorderBrush
import com.neekhar.projectortvlauncher.core.update.ApkRelease
import com.neekhar.projectortvlauncher.core.update.ApkUpdateState
import com.neekhar.projectortvlauncher.data.system.SystemStatus

/**
 * tvOS 17/18/26-inspired right-side Control Center drawer.
 * Floats cleanly over a dimmed backdrop with full focus capture and one-click system & launcher controls.
 */
@Composable
fun ControlCenterDrawer(
    systemStatus: SystemStatus,
    jellyfinConnection: JellyfinConnection,
    hiddenAppsCount: Int,
    ambientScreensaverEnabled: Boolean,
    updateState: ApkUpdateState,
    onAutoFocus: () -> Unit,
    onAutoKeystone: () -> Unit,
    onSleepAmbient: () -> Unit,
    onOpenWifi: () -> Unit,
    onOpenBluetooth: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onOpenJellyfinSetup: () -> Unit,
    onOpenHiddenApps: () -> Unit,
    onToggleAmbient: () -> Unit,
    onReloadAndClearCache: () -> Unit,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: (ApkRelease) -> Unit,
    onInstallReadyUpdate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstFocusRequester = remember { FocusRequester() }
    RequestInitialFocus(focusRequester = firstFocusRequester)

    val drawerShape = remember { RoundedCornerShape(ArcMetrics.DrawerCornerRadius) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ArcColors.scrimDim),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(top = 20.dp, bottom = 20.dp, end = 24.dp)
                .width(376.dp)
                .fillMaxHeight()
                .clip(drawerShape)
                .background(ArcColors.glassDrawer)
                .border(
                    width = 1.dp,
                    brush = specularBorderBrush(focused = true),
                    shape = drawerShape,
                )
                .padding(horizontal = 20.dp, vertical = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header: Clock, Date & Status indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column {
                    Text(
                        text = systemStatus.timeText.ifBlank { "--:--" },
                        color = ArcColors.textPrimary,
                        style = TabularNumStyle.copy(
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = (-1.2).sp,
                        ),
                    )
                    Text(
                        text = systemStatus.dateText,
                        color = ArcColors.textSecondary,
                        fontSize = 13.5.sp,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "ARC",
                        color = ArcColors.textFaint,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 2.sp,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        color = ArcColors.textFaint,
                        style = TabularNumStyle.copy(fontSize = 11.5.sp),
                    )
                }
            }

            GlassDivider()

            // Quick Controls Grid (Projector Calibration + System)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ControlCenterQuickTile(
                        title = "Auto Focus",
                        subtitle = "Lens Calibration",
                        icon = Icons.Rounded.CenterFocusStrong,
                        active = false,
                        onClick = onAutoFocus,
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(firstFocusRequester),
                    )
                    ControlCenterQuickTile(
                        title = "Auto Keystone",
                        subtitle = "Screen Align",
                        icon = Icons.Rounded.CropFree,
                        active = false,
                        onClick = onAutoKeystone,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ControlCenterQuickTile(
                        title = "Ambient",
                        subtitle = "Dim & Sleep",
                        icon = Icons.Rounded.Bedtime,
                        active = false,
                        onClick = onSleepAmbient,
                        modifier = Modifier.weight(1f),
                    )
                    ControlCenterQuickTile(
                        title = "Wi-Fi",
                        subtitle = systemStatus.networkLabel,
                        icon = if (systemStatus.isNetworkConnected) {
                            Icons.Rounded.Wifi
                        } else {
                            Icons.Rounded.WifiOff
                        },
                        active = systemStatus.isNetworkConnected,
                        onClick = onOpenWifi,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ControlCenterQuickTile(
                        title = "Bluetooth",
                        subtitle = systemStatus.bluetoothDeviceName ?: "Audio & Remotes",
                        icon = if (systemStatus.isBluetoothAudioConnected) {
                            Icons.Rounded.BluetoothAudio
                        } else {
                            Icons.Rounded.Bluetooth
                        },
                        active = systemStatus.isBluetoothAudioConnected,
                        onClick = onOpenBluetooth,
                        modifier = Modifier.weight(1f),
                    )
                    ControlCenterQuickTile(
                        title = "TV Settings",
                        subtitle = "Android System",
                        icon = Icons.Rounded.Settings,
                        active = false,
                        onClick = onOpenSystemSettings,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            GlassDivider()

            // Launcher & Top Shelf Controls
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "LAUNCHER",
                    color = ArcColors.textFaint,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                )

                GlassActionButton(
                    label = "Jellyfin Top Shelf",
                    subtitle = if (jellyfinConnection.isConnected) {
                        "${jellyfinConnection.username.ifBlank { "Connected" }} · ${jellyfinConnection.serverName.ifBlank { jellyfinConnection.serverUrl }}"
                    } else {
                        "Link 192.168.0.7:8096 for Continue Watching"
                    },
                    trailingText = if (jellyfinConnection.isConnected) "Linked" else "Setup",
                    icon = Icons.Rounded.Movie,
                    tone = if (jellyfinConnection.isConnected) GlassButtonTone.NEUTRAL else GlassButtonTone.PRIMARY,
                    onClick = onOpenJellyfinSetup,
                    modifier = Modifier.fillMaxWidth(),
                )

                GlassActionButton(
                    label = "Hidden Apps",
                    subtitle = if (hiddenAppsCount == 0) {
                        "No apps hidden"
                    } else {
                        "Manage & restore hidden bloat apps"
                    },
                    trailingText = if (hiddenAppsCount > 0) "$hiddenAppsCount" else null,
                    icon = Icons.Rounded.VisibilityOff,
                    onClick = onOpenHiddenApps,
                    modifier = Modifier.fillMaxWidth(),
                )

                GlassActionButton(
                    label = "Ambient Screensaver",
                    subtitle = "Drifting dark clock after 5 min idle",
                    trailingText = if (ambientScreensaverEnabled) "On" else "Off",
                    icon = Icons.Rounded.DarkMode,
                    onClick = onToggleAmbient,
                    modifier = Modifier.fillMaxWidth(),
                )

                GlassActionButton(
                    label = "Reload Apps & Cache",
                    subtitle = "Rescan packages & refresh artwork",
                    icon = Icons.Rounded.Refresh,
                    onClick = onReloadAndClearCache,
                    modifier = Modifier.fillMaxWidth(),
                )

                UpdateControlRow(
                    updateState = updateState,
                    onCheckUpdate = onCheckUpdate,
                    onDownloadUpdate = onDownloadUpdate,
                    onInstallReadyUpdate = onInstallReadyUpdate,
                )
            }

            Spacer(Modifier.height(2.dp))
            Text(
                text = "Hold OK on any app to Pin, Move, Hide, or Uninstall",
                color = ArcColors.textFaint,
                fontSize = 11.5.sp,
            )
        }
    }
}

@Composable
private fun UpdateControlRow(
    updateState: ApkUpdateState,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: (ApkRelease) -> Unit,
    onInstallReadyUpdate: () -> Unit,
) {
    when (updateState) {
        is ApkUpdateState.Idle -> {
            GlassActionButton(
                label = "Software Update",
                subtitle = "Current: v${BuildConfig.VERSION_NAME}",
                trailingText = "Check",
                icon = Icons.Rounded.SystemUpdate,
                onClick = onCheckUpdate,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        is ApkUpdateState.Checking -> {
            GlassActionButton(
                label = "Checking GitHub Releases…",
                subtitle = "ayushneekhar/projector-tv-launcher",
                icon = Icons.Rounded.SystemUpdate,
                enabled = false,
                onClick = {},
                modifier = Modifier.fillMaxWidth(),
            )
        }
        is ApkUpdateState.UpToDate -> {
            GlassActionButton(
                label = "Arc is Up to Date",
                subtitle = "Installed v${updateState.currentVersion} · Latest v${updateState.latestVersion}",
                trailingText = "Recheck",
                icon = Icons.Rounded.SystemUpdate,
                onClick = onCheckUpdate,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        is ApkUpdateState.UpdateAvailable -> {
            GlassActionButton(
                label = "Update to v${updateState.release.versionName}",
                subtitle = "Download & verify SHA-256 from GitHub",
                trailingText = "Install",
                icon = Icons.Rounded.Download,
                tone = GlassButtonTone.PRIMARY,
                onClick = { onDownloadUpdate(updateState.release) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        is ApkUpdateState.Downloading -> {
            val pct = (updateState.progress * 100f).toInt().coerceIn(0, 100)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ArcColors.surfaceRaised)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Downloading v${updateState.release.versionName}…",
                        color = ArcColors.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "$pct%",
                        color = ArcColors.accent,
                        style = TabularNumStyle.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(updateState.progress.coerceIn(0.03f, 1f))
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(ArcColors.accent),
                    )
                }
            }
        }
        is ApkUpdateState.Verifying -> {
            GlassActionButton(
                label = "Verifying SHA-256…",
                subtitle = "v${updateState.release.versionName}",
                icon = Icons.Rounded.SystemUpdate,
                enabled = false,
                onClick = {},
                modifier = Modifier.fillMaxWidth(),
            )
        }
        is ApkUpdateState.ReadyToInstall -> {
            GlassActionButton(
                label = "Install v${updateState.release.versionName}",
                subtitle = "Verified & ready to install",
                trailingText = "Open",
                icon = Icons.Rounded.Download,
                tone = GlassButtonTone.PRIMARY,
                onClick = onInstallReadyUpdate,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        is ApkUpdateState.Error -> {
            GlassActionButton(
                label = "Update Check Failed",
                subtitle = updateState.message,
                trailingText = "Retry",
                icon = Icons.Rounded.SystemUpdate,
                tone = GlassButtonTone.DANGER,
                onClick = onCheckUpdate,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
