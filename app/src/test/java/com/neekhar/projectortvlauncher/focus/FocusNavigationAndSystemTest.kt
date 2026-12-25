package com.neekhar.projectortvlauncher.focus

import com.neekhar.projectortvlauncher.core.ui.FocusNavigationMath
import com.neekhar.projectortvlauncher.core.ui.GridDirection
import com.neekhar.projectortvlauncher.core.ui.IdleStage
import com.neekhar.projectortvlauncher.core.ui.IdleTracker
import com.neekhar.projectortvlauncher.core.update.ApkUpdateLogic
import com.neekhar.projectortvlauncher.data.apps.TilePaletteExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FocusNavigationAndSystemTest {

    @Test
    fun dockToGridColumnPreservationAndClamping() {
        assertEquals(3, FocusNavigationMath.dockColumnToGridFirstRowIndex(dockCol = 3, gridCount = 12))
        assertEquals(2, FocusNavigationMath.dockColumnToGridFirstRowIndex(dockCol = 5, gridCount = 3))
        assertNull(FocusNavigationMath.dockColumnToGridFirstRowIndex(dockCol = 0, gridCount = 0))

        assertEquals(4, FocusNavigationMath.gridFirstRowIndexToDockColumn(gridIndex = 4, dockCount = 6))
        assertEquals(1, FocusNavigationMath.gridFirstRowIndexToDockColumn(gridIndex = 5, dockCount = 2))
        assertTrue(FocusNavigationMath.isTopGridRow(0))
        assertTrue(FocusNavigationMath.isTopGridRow(5))
        assertFalse(FocusNavigationMath.isTopGridRow(6))
    }

    @Test
    fun gridReorderNavigationHandlesSixColumnsAndShortFinalRow() {
        // 8 items => Row 0: [0..5], Row 1: [6, 7]
        assertEquals(6, FocusNavigationMath.nextGridIndex(0, 8, GridDirection.DOWN, columns = 6))
        // Col 4 in Row 0 pressing DOWN snaps to last item (7) on short Row 1
        assertEquals(7, FocusNavigationMath.nextGridIndex(4, 8, GridDirection.DOWN, columns = 6))
        assertEquals(1, FocusNavigationMath.nextGridIndex(7, 8, GridDirection.UP, columns = 6))
        assertNull(FocusNavigationMath.nextGridIndex(2, 8, GridDirection.UP, columns = 6))
        assertNull(FocusNavigationMath.nextGridIndex(7, 8, GridDirection.DOWN, columns = 6))
        assertEquals(6, FocusNavigationMath.nextGridIndex(7, 8, GridDirection.LEFT, columns = 6))
        assertNull(FocusNavigationMath.nextGridIndex(7, 8, GridDirection.RIGHT, columns = 6))
    }

    @Test
    fun dockReorderNavigationBounds() {
        assertNull(FocusNavigationMath.nextDockIndex(0, 6, GridDirection.LEFT))
        assertEquals(1, FocusNavigationMath.nextDockIndex(0, 6, GridDirection.RIGHT))
        assertEquals(4, FocusNavigationMath.nextDockIndex(5, 6, GridDirection.LEFT))
        assertNull(FocusNavigationMath.nextDockIndex(5, 6, GridDirection.RIGHT))
        assertNull(FocusNavigationMath.nextDockIndex(2, 6, GridDirection.UP))
    }

    @Test
    fun tilePaletteExtractorClampsVibrantBrandColorsIntoDarkCinemaRange() {
        // Pure bright YouTube red pixels
        val redPixels = IntArray(24 * 24) { 0xFFFF0000.toInt() }
        val redPalette = TilePaletteExtractor.extract(redPixels)
        assertNotEquals(TilePaletteExtractor.DEFAULT_PALETTE, redPalette)

        val r = ((redPalette.primaryDarkArgb ushr 16) and 0xFF) / 255f
        val g = ((redPalette.primaryDarkArgb ushr 8) and 0xFF) / 255f
        val b = (redPalette.primaryDarkArgb and 0xFF) / 255f
        val hsvBuf = FloatArray(3)
        val hsv = TilePaletteExtractor.rgbToHsv(r, g, b, hsvBuf)
        assertTrue("rgbToHsv should reuse caller buffer", hsv === hsvBuf)

        // Ensure dark cinema luminance (never garish neon) and rich hue fidelity
        assertTrue("Expected luminance <= 0.28, got ${hsv[2]}", hsv[2] <= 0.28f)
        assertTrue("Expected luminance >= 0.14, got ${hsv[2]}", hsv[2] >= 0.14f)
        assertTrue("Expected saturation <= 0.60, got ${hsv[1]}", hsv[1] <= 0.60f)

        // Neutral gray / transparent pixels fall back gracefully to charcoal default
        val grayPixels = IntArray(24 * 24) { 0xFF808080.toInt() }
        assertEquals(TilePaletteExtractor.DEFAULT_PALETTE, TilePaletteExtractor.extract(grayPixels))
    }

    @Test
    fun apkUpdateLogicParsesReleaseAndVerifiesSha256() {
        assertTrue(ApkUpdateLogic.isNewerVersion("1.0.0", "1.1.0"))
        assertTrue(ApkUpdateLogic.isNewerVersion("1.0.0-beta1", "1.0.0"))
        assertFalse(ApkUpdateLogic.isNewerVersion("1.2.0", "1.2.0"))
        assertFalse(ApkUpdateLogic.isNewerVersion("1.2.0", "1.1.9"))

        val payload = """
            {
              "tag_name": "v1.1.0",
              "body": "Faster Top Shelf",
              "assets": [
                {
                  "name": "arc-tv-launcher-v1.1.0-debug.apk",
                  "browser_download_url": "https://github.com/ayushneekhar/projector-tv-launcher/releases/download/v1.1.0/arc-tv-launcher-v1.1.0-debug.apk",
                  "size": 4500000
                },
                {
                  "name": "arc-tv-launcher-v1.1.0-release.apk",
                  "browser_download_url": "https://github.com/ayushneekhar/projector-tv-launcher/releases/download/v1.1.0/arc-tv-launcher-v1.1.0-release.apk",
                  "size": 3200000
                },
                {
                  "name": "SHA256SUMS.txt",
                  "browser_download_url": "https://github.com/ayushneekhar/projector-tv-launcher/releases/download/v1.1.0/SHA256SUMS.txt"
                }
              ]
            }
        """.trimIndent()

        val release = ApkUpdateLogic.parseGithubReleaseJson(200, payload).getOrThrow()
        assertEquals("1.1.0", release.versionName)
        assertEquals("arc-tv-launcher-v1.1.0-release.apk", release.assetName)
        assertEquals(3200000L, release.sizeBytes)

        val tmp = File.createTempFile("arc_sha_test", ".bin")
        try {
            tmp.writeText("arc-projector-launcher")
            val computed = ApkUpdateLogic.sha256Hex(tmp)
            val sums = "$computed  dist/arc-tv-launcher-v1.1.0-release.apk\n"
            val parsedHash = ApkUpdateLogic.parseSha256FromSums(sums, "arc-tv-launcher-v1.1.0-release.apk")
            assertEquals(computed, parsedHash)
            assertTrue(ApkUpdateLogic.verifySha256(tmp, parsedHash))
            assertFalse(ApkUpdateLogic.verifySha256(tmp, "0".repeat(64)))
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun idleTrackerTransitionsAfterFiveMinutesAndWakesOnActivity() {
        var now = 1_000L
        val tracker = IdleTracker(monoClockMs = { now })

        assertEquals(IdleStage.ACTIVE, tracker.evaluateNow())

        now += IdleTracker.AMBIENT_THRESHOLD_MS - 1L
        assertEquals(IdleStage.ACTIVE, tracker.evaluateNow())

        now += 1L
        assertEquals(IdleStage.AMBIENT, tracker.evaluateNow())

        tracker.recordUserActivity()
        assertEquals(IdleStage.ACTIVE, tracker.stage.value)

        tracker.autoAmbientEnabled = false
        now += IdleTracker.AMBIENT_THRESHOLD_MS * 2
        assertEquals(IdleStage.ACTIVE, tracker.evaluateNow())

        tracker.enterAmbientNow()
        assertEquals(IdleStage.AMBIENT, tracker.stage.value)
    }
}
