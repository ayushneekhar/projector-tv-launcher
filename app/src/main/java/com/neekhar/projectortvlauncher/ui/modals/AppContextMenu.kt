package com.neekhar.projectortvlauncher.ui.modals

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.neekhar.projectortvlauncher.core.theme.ArcColors
import com.neekhar.projectortvlauncher.core.theme.ArcMetrics
import com.neekhar.projectortvlauncher.core.ui.GlassActionButton
import com.neekhar.projectortvlauncher.core.ui.GlassButtonTone
import com.neekhar.projectortvlauncher.core.ui.GlassDivider
import com.neekhar.projectortvlauncher.core.ui.RequestInitialFocus
import com.neekhar.projectortvlauncher.core.ui.specularBorderBrush
import com.neekhar.projectortvlauncher.data.apps.InstalledApp

/**
 * Long-Press OK / Menu App Options modal:
 * Move, Pin/Unpin Top Row, Hide, App Info, and Uninstall.
 */
@Composable
fun AppContextMenuModal(
    app: InstalledApp,
    isPinnedInDock: Boolean,
    cacheEpoch: Int,
    onTogglePin: () -> Unit,
    onStartReorder: () -> Unit,
    onHideApp: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onUninstallApp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstActionRequester = remember { FocusRequester() }
    RequestInitialFocus(focusRequester = firstActionRequester, key1 = app.packageName)

    val modalShape = remember { RoundedCornerShape(ArcMetrics.ModalCornerRadius) }
    val tileReq = remember(app.packageName, cacheEpoch) { app.toTileRequest(cacheEpoch) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ArcColors.scrimHeavy),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(380.dp)
                .clip(modalShape)
                .background(ArcColors.glassModal)
                .border(
                    width = 1.dp,
                    brush = specularBorderBrush(focused = true),
                    shape = modalShape,
                )
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                AsyncImage(
                    model = tileReq,
                    contentDescription = app.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(88.dp)
                        .height(50.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ArcColors.surface),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.label,
                        color = ArcColors.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = app.packageName,
                        color = ArcColors.textFaint,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            GlassDivider(modifier = Modifier.padding(vertical = 2.dp))

            GlassActionButton(
                label = if (isPinnedInDock) "Remove from Top Row" else "Pin to Top Row",
                subtitle = if (isPinnedInDock) {
                    "Move down into the App Grid"
                } else {
                    "Keep in the floating 6-app Dock"
                },
                icon = Icons.Rounded.PushPin,
                tone = GlassButtonTone.PRIMARY,
                onClick = onTogglePin,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(firstActionRequester),
            )

            GlassActionButton(
                label = "Move App",
                subtitle = "Reorder with D-pad arrows",
                icon = Icons.Rounded.OpenWith,
                onClick = onStartReorder,
                modifier = Modifier.fillMaxWidth(),
            )

            GlassActionButton(
                label = "Hide App",
                subtitle = "Hide from Home (restore in Control Center)",
                icon = Icons.Rounded.VisibilityOff,
                onClick = onHideApp,
                modifier = Modifier.fillMaxWidth(),
            )

            GlassActionButton(
                label = "App Info",
                subtitle = "Storage, permissions & force stop",
                icon = Icons.Rounded.Info,
                onClick = onOpenAppInfo,
                modifier = Modifier.fillMaxWidth(),
            )

            if (!app.isSystemApp) {
                GlassActionButton(
                    label = "Uninstall",
                    icon = Icons.Rounded.Delete,
                    tone = GlassButtonTone.DANGER,
                    onClick = onUninstallApp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
