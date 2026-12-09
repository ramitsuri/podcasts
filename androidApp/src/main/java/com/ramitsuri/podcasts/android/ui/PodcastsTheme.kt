package com.ramitsuri.podcasts.android.ui

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.materialkolor.palettes.TonalPalette
import com.ramitsuri.podcasts.android.R
import com.ramitsuri.podcasts.android.ui.utils.BASE_SEED_COLOR_ARGB
import com.ramitsuri.podcasts.android.ui.utils.LocalIsDarkTheme
import com.ramitsuri.podcasts.android.ui.utils.colorSchemesFromSeed
import com.ramitsuri.podcasts.android.ui.utils.getColorSchemesFromImage
import com.ramitsuri.podcasts.utils.normalizeImageUrlOrNull

private const val SUCCESS_SEED_COLOR_ARGB: Int = 0xFF2E6C3B.toInt()
private const val THEME_ANIMATION_DURATION_MS = 450

@Immutable
data class ExtendedColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
)

@Immutable
data class ExtendedTypography(
    val monoSmall: TextStyle,
)

@Immutable
data class ColorSchemePair(
    val light: ColorScheme,
    val dark: ColorScheme,
) {
    fun forTheme(darkTheme: Boolean): ColorScheme = if (darkTheme) dark else light

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ColorSchemePair) return false
        return light.tokens() == other.light.tokens() && dark.tokens() == other.dark.tokens()
    }

    override fun hashCode(): Int = 31 * light.tokens().hashCode() + dark.tokens().hashCode()
}

private fun ColorScheme.tokens(): List<Color> =
    listOf(
        primary,
        onPrimary,
        primaryContainer,
        onPrimaryContainer,
        inversePrimary,
        secondary,
        onSecondary,
        secondaryContainer,
        onSecondaryContainer,
        tertiary,
        onTertiary,
        tertiaryContainer,
        onTertiaryContainer,
        background,
        onBackground,
        surface,
        onSurface,
        surfaceVariant,
        onSurfaceVariant,
        surfaceTint,
        inverseSurface,
        inverseOnSurface,
        error,
        onError,
        errorContainer,
        onErrorContainer,
        outline,
        outlineVariant,
        scrim,
        surfaceBright,
        surfaceDim,
        surfaceContainer,
        surfaceContainerHigh,
        surfaceContainerHighest,
        surfaceContainerLow,
        surfaceContainerLowest,
        primaryFixed,
        primaryFixedDim,
        onPrimaryFixed,
        onPrimaryFixedVariant,
        secondaryFixed,
        secondaryFixedDim,
        onSecondaryFixed,
        onSecondaryFixedVariant,
        tertiaryFixed,
        tertiaryFixedDim,
        onTertiaryFixed,
        onTertiaryFixedVariant,
    )

val LocalExtendedColors =
    staticCompositionLocalOf<ExtendedColors> {
        error("LocalExtendedColors not initialized")
    }

val LocalExtendedTypography =
    staticCompositionLocalOf<ExtendedTypography> {
        error("LocalExtendedTypography not initialized")
    }

private val RubikFontFamily =
    FontFamily(
        Font(R.font.rubik_semibold, FontWeight.SemiBold),
        Font(R.font.rubik_bold, FontWeight.Bold),
    )

private val PlusJakartaSansFontFamily =
    FontFamily(
        Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
        Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    )

private val SourceCodeProFontFamily =
    FontFamily(
        Font(R.font.source_code_pro_medium, FontWeight.Medium),
    )

private val PodcastsTypography =
    Typography(
        displayMedium =
            TextStyle(
                fontFamily = RubikFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 36.sp,
                lineHeight = 44.sp,
                letterSpacing = (-0.5).sp,
            ),
        displaySmall =
            TextStyle(
                fontFamily = RubikFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp,
                lineHeight = 34.sp,
                letterSpacing = (-0.25).sp,
            ),
        headlineLarge =
            TextStyle(
                fontFamily = RubikFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 26.sp,
                lineHeight = 32.sp,
                letterSpacing = (-0.25).sp,
            ),
        headlineMedium =
            TextStyle(
                fontFamily = RubikFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                letterSpacing = 0.sp,
            ),
        titleLarge =
            TextStyle(
                fontFamily = RubikFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
                lineHeight = 24.sp,
                letterSpacing = 0.sp,
            ),
        titleMedium =
            TextStyle(
                fontFamily = RubikFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                letterSpacing = 0.sp,
            ),
        titleSmall =
            TextStyle(
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.1.sp,
            ),
        bodyMedium =
            TextStyle(
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.1.sp,
            ),
        bodySmall =
            TextStyle(
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.2.sp,
            ),
        labelLarge =
            TextStyle(
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.1.sp,
            ),
        labelMedium =
            TextStyle(
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.3.sp,
            ),
        labelSmall =
            TextStyle(
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                letterSpacing = 0.3.sp,
            ),
    )

private val PodcastsExtendedTypography =
    ExtendedTypography(
        monoSmall =
            TextStyle(
                fontFamily = SourceCodeProFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.sp,
                fontFeatureSettings = "tnum",
            ),
    )

private val PodcastsShapes =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(16.dp),
        medium = RoundedCornerShape(20.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )

private val LightExtendedColors =
    ExtendedColors(
        success = Color(0xFF2E6C3B),
        onSuccess = Color(0xFFFFFFFF),
        successContainer = Color(0xFFB8F3B9),
        onSuccessContainer = Color(0xFF0B3917),
    )

private val DarkExtendedColors: ExtendedColors by lazy {
    val palette = TonalPalette.fromInt(SUCCESS_SEED_COLOR_ARGB)
    ExtendedColors(
        success = Color(palette.tone(80)),
        onSuccess = Color(palette.tone(20)),
        successContainer = Color(palette.tone(30)),
        onSuccessContainer = Color(palette.tone(90)),
    )
}

private val BaseColorSchemes: ColorSchemePair by lazy {
    val generated = colorSchemesFromSeed(BASE_SEED_COLOR_ARGB)
    val lightSurface = Color(0xFFFDF7FF)
    val lightOnSurface = Color(0xFF1D1B20)
    val darkSurface = Color(0xFF141218)
    val darkOnSurface = Color(0xFFE6E0E9)
    ColorSchemePair(
        light =
            generated.light.copy(
                primary = Color(0xFF381E73),
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFF4F378B),
                onPrimaryContainer = Color(0xFFC0A8FF),
                secondaryContainer = Color(0xFFE1D4FD),
                onSecondaryContainer = Color(0xFF645A7D),
                background = lightSurface,
                onBackground = lightOnSurface,
                surface = lightSurface,
                surfaceContainerLow = Color(0xFFF8F2FA),
                surfaceContainerHigh = Color(0xFFECE6EE),
                onSurface = lightOnSurface,
                onSurfaceVariant = Color(0xFF494551),
            ),
        dark =
            generated.dark.copy(
                primary = Color(0xFFCFBCFF),
                onPrimary = Color(0xFF381E73),
                primaryContainer = Color(0xFF4F378B),
                onPrimaryContainer = Color(0xFFC0A8FF),
                secondaryContainer = Color(0xFF4D4466),
                onSecondaryContainer = Color(0xFFBFB2DA),
                background = darkSurface,
                onBackground = darkOnSurface,
                surface = darkSurface,
                surfaceContainerLow = Color(0xFF1D1B20),
                surfaceContainer = Color(0xFF211F24),
                surfaceContainerHigh = Color(0xFF2B292F),
                onSurface = darkOnSurface,
                onSurfaceVariant = Color(0xFFCBC4D2),
            ),
    )
}

internal fun extendedColors(darkTheme: Boolean): ExtendedColors =
    if (darkTheme) DarkExtendedColors else LightExtendedColors

internal fun baseColorSchemes(): ColorSchemePair = BaseColorSchemes

internal data class ArtworkPaletteState(
    val requestedUrl: String? = null,
    val activeUrl: String? = null,
    val activeSchemes: ColorSchemePair? = null,
) {
    fun onUrlChanged(newUrl: String?): ArtworkPaletteState {
        val normalized = newUrl?.let(::normalizeImageUrlOrNull)
        if (normalized == null) {
            return ArtworkPaletteState()
        }
        return copy(requestedUrl = normalized)
    }

    fun onLoadFinished(
        url: String,
        schemes: ColorSchemePair?,
    ): ArtworkPaletteState {
        val normalized = normalizeImageUrlOrNull(url)
        if (normalized == null || normalized != requestedUrl) {
            return this
        }
        return if (schemes != null) {
            copy(activeUrl = normalized, activeSchemes = schemes)
        } else {
            copy(activeUrl = null, activeSchemes = null)
        }
    }

    fun resolveColorScheme(
        fallbackColorScheme: ColorScheme,
        darkTheme: Boolean,
    ): ColorScheme = activeSchemes?.forTheme(darkTheme) ?: fallbackColorScheme
}

@Composable
fun AppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    playingArtworkUrl: String? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    var artworkPaletteState by remember { mutableStateOf(ArtworkPaletteState()) }

    LaunchedEffect(playingArtworkUrl) {
        artworkPaletteState = artworkPaletteState.onUrlChanged(playingArtworkUrl)
        val url = playingArtworkUrl?.let(::normalizeImageUrlOrNull) ?: return@LaunchedEffect
        val extracted = getColorSchemesFromImage(context = context, url = url)
        artworkPaletteState = artworkPaletteState.onLoadFinished(url = url, schemes = extracted)
    }

    val fallbackScheme =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            baseColorSchemes().forTheme(darkTheme)
        }

    val targetColorScheme = artworkPaletteState.resolveColorScheme(fallbackScheme, darkTheme)
    val targetExtendedColors = extendedColors(darkTheme)

    val animatedColorScheme = animateColorScheme(targetColorScheme)
    val animatedExtendedColors = animateExtendedColors(targetExtendedColors)

    CompositionLocalProvider(
        LocalIsDarkTheme provides darkTheme,
        LocalExtendedColors provides animatedExtendedColors,
        LocalExtendedTypography provides PodcastsExtendedTypography,
    ) {
        MaterialTheme(
            colorScheme = animatedColorScheme,
            typography = PodcastsTypography,
            shapes = PodcastsShapes,
            content = content,
        )
    }
}

@Composable
private fun animateColor(targetValue: Color): Color =
    animateColorAsState(
        targetValue = targetValue,
        animationSpec = tween(durationMillis = THEME_ANIMATION_DURATION_MS),
        label = "themeColor",
    ).value

@Composable
private fun animateColorScheme(target: ColorScheme): ColorScheme =
    ColorScheme(
        primary = animateColor(target.primary),
        onPrimary = animateColor(target.onPrimary),
        primaryContainer = animateColor(target.primaryContainer),
        onPrimaryContainer = animateColor(target.onPrimaryContainer),
        inversePrimary = animateColor(target.inversePrimary),
        secondary = animateColor(target.secondary),
        onSecondary = animateColor(target.onSecondary),
        secondaryContainer = animateColor(target.secondaryContainer),
        onSecondaryContainer = animateColor(target.onSecondaryContainer),
        tertiary = animateColor(target.tertiary),
        onTertiary = animateColor(target.onTertiary),
        tertiaryContainer = animateColor(target.tertiaryContainer),
        onTertiaryContainer = animateColor(target.onTertiaryContainer),
        background = animateColor(target.background),
        onBackground = animateColor(target.onBackground),
        surface = animateColor(target.surface),
        onSurface = animateColor(target.onSurface),
        surfaceVariant = animateColor(target.surfaceVariant),
        onSurfaceVariant = animateColor(target.onSurfaceVariant),
        surfaceTint = animateColor(target.surfaceTint),
        inverseSurface = animateColor(target.inverseSurface),
        inverseOnSurface = animateColor(target.inverseOnSurface),
        error = animateColor(target.error),
        onError = animateColor(target.onError),
        errorContainer = animateColor(target.errorContainer),
        onErrorContainer = animateColor(target.onErrorContainer),
        outline = animateColor(target.outline),
        outlineVariant = animateColor(target.outlineVariant),
        scrim = animateColor(target.scrim),
        surfaceBright = animateColor(target.surfaceBright),
        surfaceDim = animateColor(target.surfaceDim),
        surfaceContainer = animateColor(target.surfaceContainer),
        surfaceContainerHigh = animateColor(target.surfaceContainerHigh),
        surfaceContainerHighest = animateColor(target.surfaceContainerHighest),
        surfaceContainerLow = animateColor(target.surfaceContainerLow),
        surfaceContainerLowest = animateColor(target.surfaceContainerLowest),
        primaryFixed = animateColor(target.primaryFixed),
        primaryFixedDim = animateColor(target.primaryFixedDim),
        onPrimaryFixed = animateColor(target.onPrimaryFixed),
        onPrimaryFixedVariant = animateColor(target.onPrimaryFixedVariant),
        secondaryFixed = animateColor(target.secondaryFixed),
        secondaryFixedDim = animateColor(target.secondaryFixedDim),
        onSecondaryFixed = animateColor(target.onSecondaryFixed),
        onSecondaryFixedVariant = animateColor(target.onSecondaryFixedVariant),
        tertiaryFixed = animateColor(target.tertiaryFixed),
        tertiaryFixedDim = animateColor(target.tertiaryFixedDim),
        onTertiaryFixed = animateColor(target.onTertiaryFixed),
        onTertiaryFixedVariant = animateColor(target.onTertiaryFixedVariant),
    )

@Composable
private fun animateExtendedColors(target: ExtendedColors): ExtendedColors =
    ExtendedColors(
        success = animateColor(target.success),
        onSuccess = animateColor(target.onSuccess),
        successContainer = animateColor(target.successContainer),
        onSuccessContainer = animateColor(target.onSuccessContainer),
    )
