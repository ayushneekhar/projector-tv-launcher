package com.neekhar.projectortvlauncher.data.apps

import androidx.compose.runtime.Immutable
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Projector-safe dark cinema palette synthesized from an app icon's dominant brand hue.
 * Pure Kotlin (no android.graphics dependency) so it runs cleanly in JVM unit tests.
 */
@Immutable
data class TilePalette(
    val primaryDarkArgb: Int,
    val secondaryDarkArgb: Int,
    val spotlightArgb: Int,
    val heroTintArgb: Int,
)

object TilePaletteExtractor {
    val DEFAULT_PALETTE = TilePalette(
        primaryDarkArgb = 0xFF1A1B1E.toInt(),
        secondaryDarkArgb = 0xFF0E0F11.toInt(),
        spotlightArgb = 0xFF282A2F.toInt(),
        heroTintArgb = 0xFF1C1E22.toInt(),
    )

    /**
     * Extracts a tasteful, low-luminance brand palette from raw ARGB pixels.
     * Ignores transparent pixels and near-neutral grays/blacks/whites, then clamps HSV
     * saturation & value into a dark cinema range so no tile ever looks garish or neon.
     */
    fun extract(pixels: IntArray): TilePalette {
        if (pixels.isEmpty()) return DEFAULT_PALETTE

        // 18 hue buckets (20 deg each) weighted by saturation * mid-tone visibility
        val bucketWeight = FloatArray(18)
        val bucketHueSum = FloatArray(18)
        val bucketSatSum = FloatArray(18)
        val hsvBuf = FloatArray(3)

        var totalChromaticWeight = 0f
        for (argb in pixels) {
            val a = (argb ushr 24) and 0xFF
            if (a < 140) continue

            val r = ((argb ushr 16) and 0xFF) / 255f
            val g = ((argb ushr 8) and 0xFF) / 255f
            val b = (argb and 0xFF) / 255f

            rgbToHsv(r, g, b, hsvBuf)
            val h = hsvBuf[0]
            val s = hsvBuf[1]
            val v = hsvBuf[2]

            // Skip washed-out whites, near-blacks, and neutral grays
            if (s < 0.20f || v < 0.14f || (v > 0.94f && s < 0.30f)) continue

            val weight = s * (0.45f + 0.55f * (1f - kotlin.math.abs(v - 0.62f)))
            val idx = ((h / 20f).toInt()).coerceIn(0, 17)
            bucketWeight[idx] += weight
            bucketHueSum[idx] += h * weight
            bucketSatSum[idx] += s * weight
            totalChromaticWeight += weight
        }

        if (totalChromaticWeight < 0.8f) {
            return DEFAULT_PALETTE
        }

        var bestIdx = 0
        var bestWeight = -1f
        for (i in bucketWeight.indices) {
            if (bucketWeight[i] > bestWeight) {
                bestWeight = bucketWeight[i]
                bestIdx = i
            }
        }
        if (bestWeight <= 0f) return DEFAULT_PALETTE

        val dominantHue = (bucketHueSum[bestIdx] / bestWeight).coerceIn(0f, 360f)
        val dominantSat = (bucketSatSum[bestIdx] / bestWeight).coerceIn(0f, 1f)

        val clampedSat = dominantSat.coerceIn(0.28f, 0.56f)
        val primary = hsvToArgb(dominantHue, clampedSat, 0.22f)
        val secondary = hsvToArgb((dominantHue + 12f) % 360f, clampedSat * 0.85f, 0.11f)
        val spotlight = hsvToArgb(dominantHue, (clampedSat * 0.92f).coerceIn(0.22f, 0.50f), 0.31f)
        val heroTint = hsvToArgb(dominantHue, (clampedSat * 0.88f).coerceIn(0.22f, 0.48f), 0.24f)

        return TilePalette(
            primaryDarkArgb = primary,
            secondaryDarkArgb = secondary,
            spotlightArgb = spotlight,
            heroTintArgb = heroTint,
        )
    }

    internal fun rgbToHsv(r: Float, g: Float, b: Float, out: FloatArray = FloatArray(3)): FloatArray {
        val cMax = max(r, max(g, b))
        val cMin = min(r, min(g, b))
        val delta = cMax - cMin

        val h = when {
            delta <= 0.0001f -> 0f
            cMax == r -> 60f * (((g - b) / delta) % 6f)
            cMax == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        val s = if (cMax <= 0.0001f) 0f else delta / cMax
        out[0] = h
        out[1] = s
        out[2] = cMax
        return out
    }

    internal fun hsvToArgb(h: Float, s: Float, v: Float, alpha: Int = 0xFF): Int {
        val hue = ((h % 360f) + 360f) % 360f
        val sat = s.coerceIn(0f, 1f)
        val value = v.coerceIn(0f, 1f)
        val c = value * sat
        val x = c * (1f - kotlin.math.abs((hue / 60f) % 2f - 1f))
        val m = value - c

        val (rf, gf, bf) = when {
            hue < 60f -> Triple(c, x, 0f)
            hue < 120f -> Triple(x, c, 0f)
            hue < 180f -> Triple(0f, c, x)
            hue < 240f -> Triple(0f, x, c)
            hue < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }

        val r = ((rf + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((gf + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((bf + m) * 255f).roundToInt().coerceIn(0, 255)
        return ((alpha and 0xFF) shl 24) or (r shl 16) or (g shl 8) or b
    }
}
