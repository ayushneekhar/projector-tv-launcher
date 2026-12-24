package com.neekhar.projectortvlauncher.core.ui

import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable

/**
 * tvOS-like vertical focus scrolling for the Home LazyColumn.
 *
 * - Anything focused inside the "top section" (Top Shelf stage + Floating Dock) glides the
 *   list all the way back to its top, so the full-bleed Top Shelf is revealed again.
 * - Every other focused child (App Grid rows) is parked at a calm pivot ([pivotFraction] of the
 *   viewport height from the top) instead of being nudged to the nearest edge.
 *
 * Both rules come from one spec, so there is no competing `animateScrollToItem(0)` call
 * pulling the list in the opposite direction mid-glide. Compose re-evaluates
 * [calculateScrollDistance] every animation frame, which keeps the glide convergent.
 *
 * The top-section check is geometric (child leading edge vs. the visible top-section items),
 * so it never depends on focus-callback ordering.
 */
@Stable
class LauncherBringIntoViewSpec(
    private val listState: LazyListState,
    private val topSectionKeys: Set<Any>,
    private val firstItemHeightPx: () -> Int,
    private val pivotFraction: Float = 0.3f,
) : BringIntoViewSpec {

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        distanceToTopFor(offset)?.let { return it }
        return pivotScrollDistance(offset, size, containerSize, pivotFraction)
    }

    /** Returns the (negative) scroll delta that restores the list top, or null if [offset] is not in the top section. */
    private fun distanceToTopFor(childLeadingEdge: Float): Float? {
        val visible = listState.layoutInfo.visibleItemsInfo
        val topItems = visible.filter { it.key in topSectionKeys }
        if (topItems.isEmpty()) return null
        val sectionEnd = topItems.maxOf { it.offset + it.size }
        if (childLeadingEdge >= sectionEnd) return null

        val first = visible.firstOrNull() ?: return null
        val scrolledFromTop = when (first.index) {
            0 -> -first.offset.toFloat()
            1 -> firstItemHeightPx().takeIf { it > 0 }?.let { it - first.offset.toFloat() }
            else -> null
        } ?: return null
        return -scrolledFromTop.coerceAtLeast(0f)
    }

    companion object {
        /** Pure pivot math (mirrors androidx.tv's PivotBringIntoViewSpec with childFraction = 0). */
        fun pivotScrollDistance(
            offset: Float,
            size: Float,
            containerSize: Float,
            pivotFraction: Float,
        ): Float {
            val initialTarget = pivotFraction * containerSize
            val spaceAvailable = containerSize - initialTarget
            val target = if (size <= containerSize && spaceAvailable < size) {
                containerSize - size
            } else {
                initialTarget
            }
            return offset - target
        }
    }
}
