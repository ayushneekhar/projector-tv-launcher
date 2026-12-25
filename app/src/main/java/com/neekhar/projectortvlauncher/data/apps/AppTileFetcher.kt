package com.neekhar.projectortvlauncher.data.apps

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.request.Options
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Off-thread pre-scaled 16:9 artwork pipeline for Android TV apps.
 *
 * - Prefers official 16:9 Leanback banners (`ActivityInfo.banner` / `ApplicationInfo.banner`),
 *   decoded & cropped to exact 320x180 px RGB_565 (~115 KB in memory).
 * - Synthesizes Apple TV-grade 16:9 dark palette cards for icon-only/sideloaded apps using
 *   [TilePaletteExtractor] + subtle radial spotlight + centered rounded icon with soft shadow.
 * - Persists rendered tiles in `cacheDir/app_tiles/` and scrim-baked 640x360 hero backdrops in
 *   `cacheDir/app_heroes/` as WebP (quality 90) decoded into RGB_565 for fast cold starts and
 *   halved GPU texture upload bandwidth.
 */
class AppArtworkStore(context: Context) {
    private val appContext = context.applicationContext
    private val packageManager: PackageManager = appContext.packageManager
    private val tileCacheDir: File = File(appContext.cacheDir, "app_tiles").apply { mkdirs() }
    private val heroCacheDir: File = File(appContext.cacheDir, "app_heroes").apply { mkdirs() }
    private val paletteCache = ConcurrentHashMap<String, TilePalette>()

    fun cachedPalette(packageName: String): TilePalette? = paletteCache[packageName]

    fun clearCache() {
        paletteCache.clear()
        tileCacheDir.listFiles()?.forEach { runCatching { it.delete() } }
        heroCacheDir.listFiles()?.forEach { runCatching { it.delete() } }
    }

    suspend fun loadOrRenderTile(request: AppTileRequest): Bitmap = withContext(Dispatchers.IO) {
        val safeFileName = sanitizeFileName(
            "${request.packageName}_${request.versionCode}_${request.lastUpdateTime}.webp",
        )
        val cachedFile = File(tileCacheDir, safeFileName)

        if (cachedFile.isFile && cachedFile.length() > 0L) {
            decodeRgb565File(cachedFile)?.let { return@withContext it }
        }

        val rendered = renderTileBitmap(request)
        saveWebpAtomically(tileCacheDir, cachedFile, rendered)
        rendered
    }

    suspend fun loadOrRenderHeroBackdrop(request: AppHeroBackdropRequest): Bitmap = withContext(Dispatchers.IO) {
        val safeFileName = sanitizeFileName(
            "${request.packageName}_${request.versionCode}_${request.lastUpdateTime}_${request.hasBanner}.webp",
        )
        val cachedFile = File(heroCacheDir, safeFileName)

        if (cachedFile.isFile && cachedFile.length() > 0L) {
            decodeRgb565File(cachedFile)?.let { return@withContext it }
        }

        val palette = paletteCache[request.packageName] ?: run {
            val tile = loadOrRenderTile(
                AppTileRequest(
                    packageName = request.packageName,
                    activityName = request.activityName,
                    lastUpdateTime = request.lastUpdateTime,
                    versionCode = request.versionCode,
                    hasBanner = request.hasBanner,
                    cacheEpoch = request.cacheEpoch,
                ),
            )
            val extracted = paletteCache[request.packageName] ?: extractPaletteFromBitmap(tile).also {
                paletteCache[request.packageName] = it
            }
            tile.recycle()
            extracted
        }

        // Render a smooth 640x360 RGB_565 cinematic dark wash with baked-in legibility scrims
        val w = HERO_WIDTH
        val h = HERO_HEIGHT
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        val canvas = Canvas(out)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                w.toFloat(),
                h.toFloat(),
                intArrayOf(palette.heroTintArgb, palette.secondaryDarkArgb, 0xFF000000.toInt()),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Subtle atmospheric spotlight on the right side (leaves left side crisp for editorial title)
        val spotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.72f,
                h * 0.36f,
                w * 0.52f,
                intArrayOf(
                    applyAlpha(palette.spotlightArgb, 0xCC),
                    applyAlpha(palette.primaryDarkArgb, 0x55),
                    0x00000000,
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), spotPaint)

        // Soft watermark of native banner on the right side if the app provides one
        val bannerDrawable = if (request.hasBanner) {
            loadBannerDrawable(request.packageName, request.activityName)
        } else {
            null
        }
        if (bannerDrawable != null) {
            val bw = 320
            val bh = 180
            val bannerBmp = renderDrawableCenterCrop(bannerDrawable, bw, bh)
            val dst = RectF(w * 0.44f, h * 0.14f, w * 0.94f, h * 0.64f)
            val roundedPath = Path().apply { addRoundRect(dst, 22f, 22f, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(roundedPath)
            val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = 96
            }
            canvas.drawBitmap(bannerBmp, null, dst, imgPaint)
            canvas.restore()
            bannerBmp.recycle()
        }

        // Bake horizontal editorial legibility scrim directly into the hero bitmap
        val horizontalScrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                w.toFloat(),
                0f,
                intArrayOf(
                    0xE0000000.toInt(),
                    0x96000000.toInt(),
                    0x2E000000,
                    0x40000000,
                ),
                floatArrayOf(0.0f, 0.45f, 0.78f, 1.0f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), horizontalScrimPaint)

        // Bake vertical seamless bottom fade into pure #000000 directly into the hero bitmap
        val verticalScrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                0f,
                h.toFloat(),
                intArrayOf(
                    0x45000000,
                    0x14000000,
                    0xB8000000.toInt(),
                    0xF2000000.toInt(),
                    0xFF000000.toInt(),
                ),
                floatArrayOf(0.0f, 0.32f, 0.68f, 0.90f, 1.0f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), verticalScrimPaint)

        saveWebpAtomically(heroCacheDir, cachedFile, out)
        out
    }

    private fun renderTileBitmap(request: AppTileRequest): Bitmap {
        val bannerDrawable = if (request.hasBanner) {
            loadBannerDrawable(request.packageName, request.activityName)
        } else {
            null
        }

        if (bannerDrawable != null) {
            val bmp = renderDrawableCenterCrop(bannerDrawable, TILE_WIDTH, TILE_HEIGHT)
            paletteCache[request.packageName] = extractPaletteFromBitmap(bmp)
            return bmp
        }

        val iconDrawable = loadIconDrawable(request.packageName, request.activityName)
        return synthesizeAdaptiveTile(request.packageName, iconDrawable)
    }

    private fun synthesizeAdaptiveTile(packageName: String, iconDrawable: Drawable?): Bitmap {
        val out = Bitmap.createBitmap(TILE_WIDTH, TILE_HEIGHT, Bitmap.Config.RGB_565)
        val canvas = Canvas(out)

        val iconBmp = iconDrawable?.let { renderDrawableFit(it, ICON_RENDER_PX, ICON_RENDER_PX) }
        val palette = if (iconBmp != null) {
            extractPaletteFromBitmap(iconBmp)
        } else {
            TilePaletteExtractor.DEFAULT_PALETTE
        }
        paletteCache[packageName] = palette

        // 1. Deep projector-safe diagonal brand gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                TILE_WIDTH.toFloat(),
                TILE_HEIGHT.toFloat(),
                palette.primaryDarkArgb,
                palette.secondaryDarkArgb,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, TILE_WIDTH.toFloat(), TILE_HEIGHT.toFloat(), bgPaint)

        // 2. Centered radial ambient spotlight behind the icon
        val spotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                TILE_WIDTH * 0.5f,
                TILE_HEIGHT * 0.46f,
                TILE_WIDTH * 0.46f,
                intArrayOf(
                    applyAlpha(palette.spotlightArgb, 0xCC),
                    applyAlpha(palette.primaryDarkArgb, 0x38),
                    0x00000000,
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, TILE_WIDTH.toFloat(), TILE_HEIGHT.toFloat(), spotPaint)

        // 3. Soft ambient drop shadow & centered rounded squircle app icon
        if (iconBmp != null) {
            val iconSize = 96f
            val left = (TILE_WIDTH - iconSize) / 2f
            val top = (TILE_HEIGHT - iconSize) / 2f
            val iconRect = RectF(left, top, left + iconSize, top + iconSize)

            // Soft layered shadow under icon
            val shadowRect = RectF(left - 4f, top + 6f, left + iconSize + 4f, top + iconSize + 10f)
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x55000000
            }
            canvas.drawRoundRect(shadowRect, 24f, 24f, shadowPaint)

            val clipPath = Path().apply {
                addRoundRect(iconRect, 22f, 22f, Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(clipPath)
            val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(iconBmp, null, iconRect, drawPaint)
            canvas.restore()

            // Subtle specular rim around icon tile
            val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.25f
                shader = LinearGradient(
                    0f,
                    iconRect.top,
                    0f,
                    iconRect.bottom,
                    0x38FFFFFF,
                    0x0CFFFFFF,
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(iconRect, 22f, 22f, rimPaint)
            iconBmp.recycle()
        }

        // 4. Gentle top-edge sheen across the card
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                0f,
                TILE_HEIGHT * 0.42f,
                0x14FFFFFF,
                0x00FFFFFF,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, TILE_WIDTH.toFloat(), TILE_HEIGHT * 0.42f, sheenPaint)

        return out
    }

    private fun loadBannerDrawable(packageName: String, activityName: String): Drawable? {
        if (activityName.isNotBlank()) {
            val comp = ComponentName(packageName, activityName)
            runCatching { packageManager.getActivityBanner(comp) }.getOrNull()?.let { return it }
        }
        return runCatching { packageManager.getApplicationBanner(packageName) }.getOrNull()
    }

    private fun loadIconDrawable(packageName: String, activityName: String): Drawable? {
        if (activityName.isNotBlank()) {
            val comp = ComponentName(packageName, activityName)
            runCatching { packageManager.getActivityIcon(comp) }.getOrNull()?.let { return it }
        }
        return runCatching { packageManager.getApplicationIcon(packageName) }.getOrNull()
    }

    private fun renderDrawableCenterCrop(drawable: Drawable, width: Int, height: Int): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
        val canvas = Canvas(bmp)
        canvas.drawColor(0xFF141414.toInt())
        val iw = drawable.intrinsicWidth.takeIf { it > 0 } ?: width
        val ih = drawable.intrinsicHeight.takeIf { it > 0 } ?: height
        val scale = max(width.toFloat() / iw.toFloat(), height.toFloat() / ih.toFloat())
        val scaledW = (iw * scale).roundToInt().coerceAtLeast(width)
        val scaledH = (ih * scale).roundToInt().coerceAtLeast(height)
        val left = (width - scaledW) / 2
        val top = (height - scaledH) / 2
        drawable.bounds = Rect(left, top, left + scaledW, top + scaledH)
        drawable.draw(canvas)
        return bmp
    }

    private fun renderDrawableFit(drawable: Drawable, width: Int, height: Int): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, width, height)
        drawable.draw(canvas)
        return bmp
    }

    private fun decodeRgb565File(file: File): Bitmap? {
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun saveWebpAtomically(dir: File, targetFile: File, bitmap: Bitmap) {
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            val tmp = File(dir, "${targetFile.name}.tmp")
            FileOutputStream(tmp).use { out ->
                bitmap.compress(format, WEBP_QUALITY, out)
            }
            if (!tmp.renameTo(targetFile)) {
                tmp.copyTo(targetFile, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._-]"), "_")

    private fun extractPaletteFromBitmap(source: Bitmap): TilePalette {
        val sample = Bitmap.createScaledBitmap(source, 24, 24, true)
        val pixels = IntArray(24 * 24)
        sample.getPixels(pixels, 0, 24, 0, 0, 24, 24)
        if (sample !== source) sample.recycle()
        return TilePaletteExtractor.extract(pixels)
    }

    private fun applyAlpha(argb: Int, alpha: Int): Int =
        ((alpha and 0xFF) shl 24) or (argb and 0x00FFFFFF)

    companion object {
        const val TILE_WIDTH = 320
        const val TILE_HEIGHT = 180
        private const val ICON_RENDER_PX = 128
        private const val HERO_WIDTH = 640
        private const val HERO_HEIGHT = 360
        private const val WEBP_QUALITY = 90
    }
}

class AppTileKeyer : Keyer<AppTileRequest> {
    override fun key(data: AppTileRequest, options: Options): String = data.stableKey
}

class AppTileFetcher(
    private val request: AppTileRequest,
    private val store: AppArtworkStore,
) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val bmp = store.loadOrRenderTile(request)
        return ImageFetchResult(
            image = bmp.asImage(),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(private val store: AppArtworkStore) : Fetcher.Factory<AppTileRequest> {
        override fun create(data: AppTileRequest, options: Options, imageLoader: ImageLoader): Fetcher =
            AppTileFetcher(data, store)
    }
}

class AppHeroBackdropKeyer : Keyer<AppHeroBackdropRequest> {
    override fun key(data: AppHeroBackdropRequest, options: Options): String = data.stableKey
}

class AppHeroBackdropFetcher(
    private val request: AppHeroBackdropRequest,
    private val store: AppArtworkStore,
) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val bmp = store.loadOrRenderHeroBackdrop(request)
        return ImageFetchResult(
            image = bmp.asImage(),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(private val store: AppArtworkStore) : Fetcher.Factory<AppHeroBackdropRequest> {
        override fun create(data: AppHeroBackdropRequest, options: Options, imageLoader: ImageLoader): Fetcher =
            AppHeroBackdropFetcher(data, store)
    }
}
