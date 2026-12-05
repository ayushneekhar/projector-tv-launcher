package com.neekhar.projectortvlauncher.ui.modals

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neekhar.projectortvlauncher.core.theme.ArcColors
import com.neekhar.projectortvlauncher.core.theme.ArcMetrics
import com.neekhar.projectortvlauncher.core.ui.GlassActionButton
import com.neekhar.projectortvlauncher.core.ui.GlassButtonTone
import com.neekhar.projectortvlauncher.core.ui.GlassDivider
import com.neekhar.projectortvlauncher.core.ui.RequestInitialFocus
import com.neekhar.projectortvlauncher.core.ui.specularBorderBrush
import com.neekhar.projectortvlauncher.data.apps.InstalledApp

/**
 * Modal for inspecting and restoring apps previously hidden from the launcher.
 */
@Composable
fun HiddenAppsModal(
    hiddenApps: List<InstalledApp>,
    onUnhide: (InstalledApp) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstRequester = remember { FocusRequester() }
    RequestInitialFocus(focusRequester = firstRequester, key1 = hiddenApps.size)

    val modalShape = remember { RoundedCornerShape(ArcMetrics.ModalCornerRadius) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ArcColors.scrimHeavy),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(440.dp)
                .clip(modalShape)
                .background(ArcColors.glassModal)
                .border(
                    width = 1.dp,
                    brush = specularBorderBrush(focused = true),
                    shape = modalShape,
                )
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Hidden Apps",
                color = ArcColors.textPrimary,
                fontSize = 21.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (hiddenApps.isEmpty()) {
                    "No apps are currently hidden. Hold OK on any tile to hide bloatware."
                } else {
                    "Select an app below to restore it to your Home Grid."
                },
                color = ArcColors.textSecondary,
                fontSize = 13.5.sp,
            )

            GlassDivider()

            if (hiddenApps.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(
                        items = hiddenApps,
                        key = { _, app -> app.packageName },
                    ) { index, app ->
                        GlassActionButton(
                            label = app.label,
                            subtitle = app.packageName,
                            trailingText = "Restore",
                            icon = Icons.Rounded.Visibility,
                            tone = GlassButtonTone.NEUTRAL,
                            onClick = { onUnhide(app) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (index == 0) Modifier.focusRequester(firstRequester) else Modifier,
                                ),
                        )
                    }
                }
            }

            GlassActionButton(
                label = "Done",
                icon = Icons.Rounded.Close,
                tone = GlassButtonTone.PRIMARY,
                onClick = onClose,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (hiddenApps.isEmpty()) Modifier.focusRequester(firstRequester) else Modifier,
                    ),
            )
        }
    }
}
