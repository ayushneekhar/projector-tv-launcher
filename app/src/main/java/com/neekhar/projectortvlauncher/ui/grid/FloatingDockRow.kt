package com.neekhar.projectortvlauncher.ui.grid

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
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
 * hosting up to 6 pinned 16:9 apps aligned to the 6-column App Grid below. The capsule wraps
 * only the tile row; the focus-only app label floats beneath it (tvOS style).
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
    val capsuleSheenBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.05f),
                Color.Transparent,
            ),
        )
    }
    val borderBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                ArcColors.glassDockHighlight,
                ArcColors.glassDockEdgeBottom,
            ),
        )
    }

    // Slot whose 16:9 tile currently holds D-pad focus (drives the hoisted focus-only label)
    var focusedSlot by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ArcMetrics.SafeHorizontal - DockInnerPadding),
    ) {
        // Frosted glass capsule hugging ONLY the 16:9 tile row with balanced top/bottom padding.
        // Shape-aware backgrounds (no clip) let the 1.09x focus lift + ambient shadow render
        // cleanly past the capsule edge instead of being sheared off.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ArcColors.glassDock, capsuleShape)
                .background(capsuleSheenBrush, capsuleShape)
                .border(width = 1.dp, brush = borderBrush, shape = capsuleShape)
                .padding(horizontal = DockInnerPadding, vertical = DockInnerPadding),
            horizontalArrangement = Arrangement.spacedBy(ArcMetrics.ColumnGap),
            verticalAlignment = Alignment.CenterVertically,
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
                        showLabel = false,
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { state ->
                                if (state.hasFocus) {
                                    focusedSlot = slotIndex
                                } else if (focusedSlot == slotIndex) {
                                    focusedSlot = null
                                }
                            }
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

        Spacer(Modifier.height(DockLabelGap))

        // tvOS focus-only app label floating beneath the capsule, column-aligned with its tile
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DockInnerPadding),
            horizontalArrangement = Arrangement.spacedBy(ArcMetrics.ColumnGap),
        ) {
            for (slotIndex in 0 until ArcMetrics.DockColumns) {
                val app = dockApps.getOrNull(slotIndex)
                if (app != null) {
                    val isReordering = reorderingPackage == app.packageName
                    AppCardLabel(
                        app = app,
                        visible = isReordering || focusedSlot == slotIndex,
                        isReordering = isReordering,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

private val DockInnerPadding = 14.dp
private val DockLabelGap = 9.dp
