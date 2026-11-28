package id.hpdealfinder.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class MallHuntSemanticColors(
    val freeBg: Color,
    val freeText: Color,
    val reviewBg: Color,
    val reviewText: Color,
    val warningBg: Color,
    val warningText: Color,
    val soldOutBg: Color,
    val soldOutText: Color,
    val cardBorder: Color,
    val hairline: Color,
    val spineLine: Color,
    val verifiedBlue: Color,
    val likeRed: Color
)

private val LightSemanticColors = MallHuntSemanticColors(
    freeBg = EmeraldSoftBg,
    freeText = EmeraldSoftText,
    reviewBg = SkyReviewBg,
    reviewText = SkyReviewText,
    warningBg = AmberQuotaBg,
    warningText = AmberQuotaText,
    soldOutBg = CoralErrorBg,
    soldOutText = CoralErrorText,
    cardBorder = ThreadsLightOutline,
    hairline = ThreadsLightOutline,
    spineLine = Color(0xFFDADADA),
    verifiedBlue = ThreadsVerifiedBlue,
    likeRed = ThreadsLikeRed
)

private val DarkSemanticColors = MallHuntSemanticColors(
    freeBg = MintDarkSoftBg,
    freeText = MintDarkSoftText,
    reviewBg = SkyDarkBg,
    reviewText = SkyDarkText,
    warningBg = AmberDarkBg,
    warningText = AmberDarkText,
    soldOutBg = CoralDarkBg,
    soldOutText = CoralDarkText,
    cardBorder = ThreadsDarkOutline,
    hairline = ThreadsDarkOutline,
    spineLine = Color(0xFF333333),
    verifiedBlue = ThreadsVerifiedBlue,
    likeRed = ThreadsLikeRed
)

val LocalMallHuntColors = staticCompositionLocalOf { LightSemanticColors }

private val LightColorScheme = lightColorScheme(
    primary = ThreadsLightInk,
    onPrimary = ThreadsLightBg,
    primaryContainer = ThreadsLightElevated,
    onPrimaryContainer = ThreadsLightInk,
    secondary = ThreadsVerifiedBlue,
    secondaryContainer = SkyReviewBg,
    onSecondaryContainer = SkyReviewText,
    tertiary = AmberQuotaText,
    tertiaryContainer = AmberQuotaBg,
    background = ThreadsLightBg,
    onBackground = ThreadsLightInk,
    surface = ThreadsLightSurface,
    onSurface = ThreadsLightInk,
    surfaceVariant = ThreadsLightElevated,
    onSurfaceVariant = ThreadsLightMuted,
    outline = ThreadsLightOutline,
    error = CoralErrorText,
    errorContainer = CoralErrorBg,
    onErrorContainer = CoralErrorText
)

private val DarkColorScheme = darkColorScheme(
    primary = ThreadsDarkInk,
    onPrimary = ThreadsDarkBg,
    primaryContainer = ThreadsDarkElevated,
    onPrimaryContainer = ThreadsDarkInk,
    secondary = ThreadsVerifiedBlue,
    secondaryContainer = SkyDarkBg,
    onSecondaryContainer = SkyDarkText,
    tertiary = AmberDarkText,
    tertiaryContainer = AmberDarkBg,
    background = ThreadsDarkBg,
    onBackground = ThreadsDarkInk,
    surface = ThreadsDarkSurface,
    onSurface = ThreadsDarkInk,
    surfaceVariant = ThreadsDarkElevated,
    onSurfaceVariant = ThreadsDarkMuted,
    outline = ThreadsDarkOutline,
    error = CoralDarkText,
    errorContainer = CoralDarkBg,
    onErrorContainer = CoralDarkText
)

@Composable
fun MallHuntTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalMallHuntColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MallHuntTypography,
            content = content
        )
    }
}
