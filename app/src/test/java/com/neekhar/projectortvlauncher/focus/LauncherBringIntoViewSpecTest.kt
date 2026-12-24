package com.neekhar.projectortvlauncher.focus

import com.neekhar.projectortvlauncher.core.ui.LauncherBringIntoViewSpec
import org.junit.Assert.assertEquals
import org.junit.Test

class LauncherBringIntoViewSpecTest {

    @Test
    fun pivot_parksChildAtPivotFraction() {
        // Child at 800px in a 1000px viewport should scroll so its top lands at 300px.
        val delta = LauncherBringIntoViewSpec.pivotScrollDistance(
            offset = 800f,
            size = 120f,
            containerSize = 1000f,
            pivotFraction = 0.3f,
        )
        assertEquals(500f, delta, 0.001f)
    }

    @Test
    fun pivot_scrollsUpForChildAbovePivot() {
        val delta = LauncherBringIntoViewSpec.pivotScrollDistance(
            offset = 100f,
            size = 120f,
            containerSize = 1000f,
            pivotFraction = 0.3f,
        )
        assertEquals(-200f, delta, 0.001f)
    }

    @Test
    fun pivot_keepsTallChildFullyVisible() {
        // 800px child cannot fit below a 300px pivot; align its bottom to the viewport end.
        val delta = LauncherBringIntoViewSpec.pivotScrollDistance(
            offset = 400f,
            size = 800f,
            containerSize = 1000f,
            pivotFraction = 0.3f,
        )
        assertEquals(200f, delta, 0.001f)
    }
}
