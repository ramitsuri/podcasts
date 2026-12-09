package com.ramitsuri.podcasts.android.ui.utils

import android.content.Context
import android.graphics.Bitmap
import androidx.collection.LruCache
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ErrorResult
import coil.request.SuccessResult
import com.materialkolor.dynamiccolor.DynamicScheme
import com.materialkolor.dynamiccolor.MaterialDynamicColors
import com.materialkolor.hct.Hct
import com.materialkolor.quantize.QuantizerCelebi
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.score.Score
import com.ramitsuri.podcasts.android.ui.ColorSchemePair
import com.ramitsuri.podcasts.utils.LogHelper
import com.ramitsuri.podcasts.utils.imageRequest
import com.ramitsuri.podcasts.utils.normalizeImageUrlOrNull
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val BASE_SEED_COLOR_ARGB: Int = 0xFF4F378B.toInt()
private const val PALETTE_IMAGE_SIZE_PX = 128
private const val MAX_QUANTIZE_COLORS = 128
private const val MAX_PALETTE_CACHE_ENTRIES = 32

private val defaultPaletteExtractor by lazy {
    ArtworkPaletteExtractor(
        cache = LruCache(MAX_PALETTE_CACHE_ENTRIES),
        dispatcher = Dispatchers.Default,
    )
}

suspend fun getColorSchemesFromImage(
    context: Context,
    url: String,
): ColorSchemePair? =
    defaultPaletteExtractor.extract(url) { normalizedUrl ->
        loadImagePixels(context = context, normalizedUrl = normalizedUrl)
    }

internal class ArtworkPaletteExtractor(
    private val cache: LruCache<String, ColorSchemePair> = LruCache(MAX_PALETTE_CACHE_ENTRIES),
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    suspend fun extract(
        url: String,
        pixelLoader: suspend (normalizedUrl: String) -> IntArray?,
    ): ColorSchemePair? {
        val normalizedUrl = normalizeImageUrlOrNull(url) ?: return null
        cache[normalizedUrl]?.let { return it }

        val pixels = pixelLoader(normalizedUrl) ?: return null
        val schemes =
            withContext(dispatcher) {
                extractColorSchemesFromPixels(pixels)
            }
        cache.put(normalizedUrl, schemes)
        return schemes
    }
}

internal fun extractColorSchemesFromPixels(pixels: IntArray): ColorSchemePair {
    if (pixels.isEmpty()) {
        return colorSchemesFromSeed(BASE_SEED_COLOR_ARGB)
    }
    val quantized = QuantizerCelebi.quantize(pixels, MAX_QUANTIZE_COLORS)
    val seedArgb =
        Score.score(
            colorsToPopulation = quantized,
            desired = 1,
            fallbackColorArgb = BASE_SEED_COLOR_ARGB,
        ).firstOrNull() ?: BASE_SEED_COLOR_ARGB
    return colorSchemesFromSeed(seedArgb)
}

internal fun colorSchemesFromSeed(seedArgb: Int): ColorSchemePair {
    val sourceHct = Hct.fromInt(seedArgb)
    val dynamicColors = MaterialDynamicColors()
    val lightScheme = SchemeTonalSpot(sourceColorHct = sourceHct, isDark = false, contrastLevel = 0.0)
    val darkScheme = SchemeTonalSpot(sourceColorHct = sourceHct, isDark = true, contrastLevel = 0.0)
    return ColorSchemePair(
        light = lightScheme.toComposeColorScheme(dynamicColors),
        dark = darkScheme.toComposeColorScheme(dynamicColors),
    )
}

private fun DynamicScheme.toComposeColorScheme(mdc: MaterialDynamicColors): ColorScheme =
    ColorScheme(
        primary = Color(mdc.primary.getArgb(this)),
        onPrimary = Color(mdc.onPrimary.getArgb(this)),
        primaryContainer = Color(mdc.primaryContainer.getArgb(this)),
        onPrimaryContainer = Color(mdc.onPrimaryContainer.getArgb(this)),
        inversePrimary = Color(mdc.inversePrimary.getArgb(this)),
        secondary = Color(mdc.secondary.getArgb(this)),
        onSecondary = Color(mdc.onSecondary.getArgb(this)),
        secondaryContainer = Color(mdc.secondaryContainer.getArgb(this)),
        onSecondaryContainer = Color(mdc.onSecondaryContainer.getArgb(this)),
        tertiary = Color(mdc.tertiary.getArgb(this)),
        onTertiary = Color(mdc.onTertiary.getArgb(this)),
        tertiaryContainer = Color(mdc.tertiaryContainer.getArgb(this)),
        onTertiaryContainer = Color(mdc.onTertiaryContainer.getArgb(this)),
        background = Color(mdc.background.getArgb(this)),
        onBackground = Color(mdc.onBackground.getArgb(this)),
        surface = Color(mdc.surface.getArgb(this)),
        onSurface = Color(mdc.onSurface.getArgb(this)),
        surfaceVariant = Color(mdc.surfaceVariant.getArgb(this)),
        onSurfaceVariant = Color(mdc.onSurfaceVariant.getArgb(this)),
        surfaceTint = Color(mdc.surfaceTint.getArgb(this)),
        inverseSurface = Color(mdc.inverseSurface.getArgb(this)),
        inverseOnSurface = Color(mdc.inverseOnSurface.getArgb(this)),
        error = Color(mdc.error.getArgb(this)),
        onError = Color(mdc.onError.getArgb(this)),
        errorContainer = Color(mdc.errorContainer.getArgb(this)),
        onErrorContainer = Color(mdc.onErrorContainer.getArgb(this)),
        outline = Color(mdc.outline.getArgb(this)),
        outlineVariant = Color(mdc.outlineVariant.getArgb(this)),
        scrim = Color(mdc.scrim.getArgb(this)),
        surfaceBright = Color(mdc.surfaceBright.getArgb(this)),
        surfaceDim = Color(mdc.surfaceDim.getArgb(this)),
        surfaceContainer = Color(mdc.surfaceContainer.getArgb(this)),
        surfaceContainerHigh = Color(mdc.surfaceContainerHigh.getArgb(this)),
        surfaceContainerHighest = Color(mdc.surfaceContainerHighest.getArgb(this)),
        surfaceContainerLow = Color(mdc.surfaceContainerLow.getArgb(this)),
        surfaceContainerLowest = Color(mdc.surfaceContainerLowest.getArgb(this)),
        primaryFixed = Color(mdc.primaryFixed.getArgb(this)),
        primaryFixedDim = Color(mdc.primaryFixedDim.getArgb(this)),
        onPrimaryFixed = Color(mdc.onPrimaryFixed.getArgb(this)),
        onPrimaryFixedVariant = Color(mdc.onPrimaryFixedVariant.getArgb(this)),
        secondaryFixed = Color(mdc.secondaryFixed.getArgb(this)),
        secondaryFixedDim = Color(mdc.secondaryFixedDim.getArgb(this)),
        onSecondaryFixed = Color(mdc.onSecondaryFixed.getArgb(this)),
        onSecondaryFixedVariant = Color(mdc.onSecondaryFixedVariant.getArgb(this)),
        tertiaryFixed = Color(mdc.tertiaryFixed.getArgb(this)),
        tertiaryFixedDim = Color(mdc.tertiaryFixedDim.getArgb(this)),
        onTertiaryFixed = Color(mdc.onTertiaryFixed.getArgb(this)),
        onTertiaryFixedVariant = Color(mdc.onTertiaryFixedVariant.getArgb(this)),
    )

private suspend fun loadImagePixels(
    context: Context,
    normalizedUrl: String,
): IntArray? {
    val request =
        context.imageRequest(normalizedUrl)
            .allowHardware(false)
            .size(PALETTE_IMAGE_SIZE_PX)
            .build()
    return when (val result = context.imageLoader.execute(request)) {
        is ErrorResult -> {
            LogHelper.v("getColorSchemesFromImage", "Error loading image: ${result.throwable}")
            null
        }

        is SuccessResult -> {
            val bitmap = result.drawable.toBitmap()
            bitmap.extractArgbPixels()
        }
    }
}

private fun Bitmap.extractArgbPixels(): IntArray {
    val argbBitmap =
        if (config == Bitmap.Config.ARGB_8888) {
            this
        } else {
            copy(Bitmap.Config.ARGB_8888, false)
        }
    return try {
        IntArray(argbBitmap.width * argbBitmap.height).also { pixels ->
            argbBitmap.getPixels(
                pixels,
                0,
                argbBitmap.width,
                0,
                0,
                argbBitmap.width,
                argbBitmap.height,
            )
        }
    } finally {
        if (argbBitmap !== this) {
            argbBitmap.recycle()
        }
    }
}
