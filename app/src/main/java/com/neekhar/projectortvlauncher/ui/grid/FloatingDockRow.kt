package com.neekhar.projectortvlauncher.ui.grid

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.neekhar.projectortvlauncher.core.theme.ArcColors
import com.neekhar.projectortvlauncher.core.theme.ArcMetrics
import com.neekhar.projectortvlauncher.core.ui.FocusNavigationMath
import com.neekhar.projectortvlauncher.core.ui.GridDirection
import com.neekhar.projectortvlauncher.data.apps.InstalledApp

/**
 * Floating tvOS Top Row Dock:
 * Translucent frosted dark glass capsule with subtle Liquid Glass top-edge specular highlight,
 * hosting up to 6 pinned 16:9 apps aligned to the 6-column App Grid below.
 */
@Composable
fun FloatingDockRow(
    dockApps: List<InstalledApp>,
    gridCount: Int,
    cacheEpoch: Int,
    reorderingPackage: String?,
    dockRequesters: List<FocusRequester>,
    gridFirstRowRequesters: List<FocusRequester>,
    upFocusRequester: FocusRequester?,
    onAppFocused: (InstalledApp, Int) -> Unit,
    onAppClick: (InstalledApp) -> Unit,
    onAppLongClick: (InstalledApp) -> Unit,
    onReorderMove: (GridDirection) -> Unit,
    onFinishReorder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val capsuleShape = remember { RoundedCornerShape(ArcMetrics.DockCornerRadius) }
    val borderBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                ArcColors.glassDockHighlight,
                ArcColors.glassDockEdgeBottom,
            ),
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ArcMetrics.SafeHorizontal - 14.dp)
            .clip(capsuleShape)
            .background(ArcColors.glassDock)
            .border(width = 1.dp, brush = borderBrush, shape = capsuleShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.05f),
                        Color.Transparent,
                    ),
                ),
            )
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ArcMetrics.ColumnGap),
            verticalAlignment = Alignment.Top,
        ) {
            for (slotIndex in 0 until ArcMetrics.DockColumns) {
                val app = dockApps.getOrNull(slotIndex)
                if (app != null) {
                    val requester = dockRequesters.getOrElse(slotIndex) { FocusRequester() }
                    val downTargetIdx = FocusNavigationMath.dockColumnToGridFirstRowIndex(
                        dockCol = slotIndex,
                        gridCount = gridCount,
                        columns = ArcMetrics.GridColumns,
                    )
                    val downRequester = downTargetIdx?.let { gridFirstRowRequesters.getOrNull(it) }

                    AppCardTile(
                        app = app,
                        cacheEpoch = cacheEpoch,
                        focusRequester = requester,
                        isReordering = reorderingPackage == app.packageName,
                        onFocused = { onAppFocused(app, slotIndex) },
                        onClick = { onAppClick(app) },
                        onLongClick = { onAppLongClick(app) },
                        onReorderMove = onReorderMove,
                        onFinishReorder = onFinishReorder,
                        modifier = Modifier
                            .weight(1f)
                            .focusProperties {
                                if (reorderingPackage == null) {
                                    if (upFocusRequester != null) {
                                        up = upFocusRequester
                                    }
                                    if (downRequester != null) {
                                        down = downRequester
                                    }
                                }
                            },
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
