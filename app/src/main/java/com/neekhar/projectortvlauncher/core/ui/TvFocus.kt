package com.neekhar.projectortvlauncher.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.delay

/**
 * Reliably requests Compose focus across frame boundaries.
 *
 * In Jetpack Compose for TV, calling `focusRequester.requestFocus()` once on frame 0
 * often fails when the target lives inside a lazy container, animated visibility block,
 * or freshly mounted drawer because its `FocusTargetNode` has not yet attached.
 */
suspend fun FocusRequester.requestFocusWithRetry(
    maxAttempts: Int = 12,
    isTargetFocused: (() -> Boolean)? = null,
): Boolean {
    repeat(maxAttempts) { attempt ->
        withFrameNanos { }
        val requested = runCatching {
            requestFocus(FocusDirection.Enter)
        }.getOrDefault(false)
        if (requested) {
            if (isTargetFocused == null) return true
            withFrameNanos { }
            if (isTargetFocused()) return true
        }
        if (attempt >= 3) {
            delay(28L)
        }
    }
    return false
}

/**
 * Declarative initial-focus and focus-restoration effect for the launcher Dock,
 * Top Shelf, Control Center drawer, and modal overlays.
 */
@Composable
fun RequestInitialFocus(
    focusRequester: FocusRequester,
    enabled: Boolean = true,
    key1: Any? = Unit,
    key2: Any? = Unit,
    key3: Any? = Unit,
    isTargetFocused: (() -> Boolean)? = null,
) {
    LaunchedEffect(focusRequester, enabled, key1, key2, key3) {
        if (enabled) {
            focusRequester.requestFocusWithRetry(isTargetFocused = isTargetFocused)
        }
    }
}

enum class GridDirection {
    LEFT,
    RIGHT,
    UP,
    DOWN,
}

/**
 * Pure focus & D-pad navigation coordinate helpers for deterministic Dock <-> Grid
 * column preservation and live Reorder ("jiggle") movement without focus traps.
 */
object FocusNavigationMath {
    /**
     * Maps a Dock column index [dockCol] to the corresponding index in the first row of the
     * App Grid, clamping cleanly when the grid has fewer items than [dockCol] + 1.
     */
    fun dockColumnToGridFirstRowIndex(
        dockCol: Int,
        gridCount: Int,
        columns: Int = 6,
    ): Int? {
        if (gridCount <= 0 || columns <= 0) return null
        val firstRowMax = minOf(gridCount, columns) - 1
        return dockCol.coerceIn(0, firstRowMax)
    }

    /**
     * Maps a first-row App Grid index [gridIndex] back up to the matching Dock column.
     */
    fun gridFirstRowIndexToDockColumn(
        gridIndex: Int,
        dockCount: Int,
        columns: Int = 6,
    ): Int? {
        if (dockCount <= 0 || columns <= 0 || gridIndex < 0) return null
        val col = gridIndex % columns
        return col.coerceIn(0, dockCount - 1)
    }

    /**
     * Returns true if [gridIndex] sits on the topmost row of the App Grid (where pressing UP
     * should cleanly transition focus back to the Floating Top Row Dock).
     */
    fun isTopGridRow(gridIndex: Int, columns: Int = 6): Boolean =
        gridIndex >= 0 && columns > 0 && gridIndex < columns

    /**
     * Computes the target swap index when moving an item inside a linear [columns]-wide grid
     * during D-pad Reorder Mode, returning null if movement would exit bounds.
     */
    fun nextGridIndex(
        currentIndex: Int,
        itemCount: Int,
        direction: GridDirection,
        columns: Int = 6,
    ): Int? {
        if (itemCount <= 1 || currentIndex !in 0 until itemCount || columns <= 0) return null
        val row = currentIndex / columns
        val col = currentIndex % columns
        return when (direction) {
            GridDirection.LEFT -> if (currentIndex > 0) currentIndex - 1 else null
            GridDirection.RIGHT -> if (currentIndex + 1 < itemCount) currentIndex + 1 else null
            GridDirection.UP -> {
                if (row == 0) null else (currentIndex - columns).coerceAtLeast(0)
            }
            GridDirection.DOWN -> {
                val below = currentIndex + columns
                when {
                    below < itemCount -> below
                    // If next row exists and has fewer items than current column, snap to its last item
                    ((row + 1) * columns) < itemCount -> itemCount - 1
                    else -> null
                }
            }
        }
    }

    /**
     * Computes the target swap index inside the single-row Dock (Left/Right).
     */
    fun nextDockIndex(
        currentIndex: Int,
        dockCount: Int,
        direction: GridDirection,
    ): Int? {
        if (dockCount <= 1 || currentIndex !in 0 until dockCount) return null
        return when (direction) {
            GridDirection.LEFT -> if (currentIndex > 0) currentIndex - 1 else null
            GridDirection.RIGHT -> if (currentIndex + 1 < dockCount) currentIndex + 1 else null
            GridDirection.UP, GridDirection.DOWN -> null
        }
    }

    /**
     * Maps a Dock column index to a sensible Top Shelf card index when pressing UP into
     * Jellyfin's Continue Watching strip.
     */
    fun dockColumnToTopShelfIndex(
        dockCol: Int,
        topShelfCount: Int,
        lastTopShelfIndex: Int,
    ): Int? {
        if (topShelfCount <= 0) return null
        if (lastTopShelfIndex in 0 until topShelfCount) return lastTopShelfIndex
        return dockCol.coerceIn(0, topShelfCount - 1)
    }
}
