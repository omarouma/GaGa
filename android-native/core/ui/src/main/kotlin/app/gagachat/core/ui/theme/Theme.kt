package app.gagachat.core.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import app.gagachat.core.ui.i18n.GagaLanguages
import app.gagachat.core.ui.i18n.LocalGagaStrings
import app.gagachat.core.ui.i18n.gagaStringsFor

internal val LightColors = lightColorScheme(
    primary = GagaGreenDark,
    onPrimary = Color.White,
    primaryContainer = GagaGreenContainer,
    onPrimaryContainer = Color(0xFF04472A),
    secondary = Color(0xFF006B52),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1EFE5),
    onSecondaryContainer = Color(0xFF04473A),
    // Tertiary is the app's second brand hue: a deep indigo used for
    // informational/secondary emphasis so the UI is not mono-green.
    tertiary = Color(0xFF3F4CB8),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE0E2FF),
    onTertiaryContainer = Color(0xFF12185C),
    inverseSurface = Color(0xFF1E3128),
    inverseOnSurface = Color(0xFFEDF6F0),
    inversePrimary = Color(0xFF7BDCA9),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutlineStrong,
    outlineVariant = LightOutline,
    surfaceTint = GagaGreen,
    surfaceContainerLowest = LightSurfaceLowest,
    surfaceContainerLow = LightSurfaceLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = LightSurfaceHighest,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    error = ErrorRed,
    onError = Color.White,
)

internal val DarkColors = darkColorScheme(
    primary = GagaGreenLight,
    onPrimary = Color(0xFF00391F),
    primaryContainer = GagaGreenDeep,
    onPrimaryContainer = Color(0xFFB9F2D2),
    secondary = Color(0xFF5FD8B8),
    onSecondary = Color(0xFF00382B),
    secondaryContainer = Color(0xFF0F4A3D),
    onSecondaryContainer = Color(0xFFB7F0DE),
    tertiary = Color(0xFFB9C2FF),
    onTertiary = Color(0xFF1B226B),
    tertiaryContainer = Color(0xFF2B3487),
    onTertiaryContainer = Color(0xFFDDE0FF),
    inverseSurface = Color(0xFFDDE5E0),
    inverseOnSurface = Color(0xFF1A2B22),
    inversePrimary = GagaGreenDeep,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutlineStrong,
    outlineVariant = DarkOutline,
    surfaceTint = GagaGreenLight,
    surfaceContainerLowest = DarkSurfaceLowest,
    surfaceContainerLow = DarkSurfaceLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceHigh,
    surfaceContainerHighest = DarkSurfaceHighest,
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

/**
 * The app's supporting accent ramp. Ten semantic hues, resolved per theme.
 *
 * Screens must read these through [GagaTheme.accents] instead of hard-coding a
 * hex value, so a single edit re-tints every surface that shares the job
 * ("everything that means *calls* is ocean blue").
 */
data class GagaAccents(
    val brand: Color,
    val ocean: Color,
    val sky: Color,
    val violet: Color,
    val plum: Color,
    val amber: Color,
    val tangerine: Color,
    val rose: Color,
    val slate: Color,
    val gold: Color,
)

internal val LightAccents = GagaAccents(
    brand = AccentBrandLight,
    ocean = AccentOceanLight,
    sky = AccentSkyLight,
    violet = AccentVioletLight,
    plum = AccentPlumLight,
    amber = AccentAmberLight,
    tangerine = AccentTangerineLight,
    rose = AccentRoseLight,
    slate = AccentSlateLight,
    gold = AccentGoldLight,
)

internal val DarkAccents = GagaAccents(
    brand = AccentBrandDark,
    ocean = AccentOceanDark,
    sky = AccentSkyDark,
    violet = AccentVioletDark,
    plum = AccentPlumDark,
    amber = AccentAmberDark,
    tangerine = AccentTangerineDark,
    rose = AccentRoseDark,
    slate = AccentSlateDark,
    gold = AccentGoldDark,
)

/**
 * Extra semantic colors that Material 3 does not model directly (chat bubbles,
 * presence dots, the accent ramp). Exposed through a CompositionLocal so
 * components can read them without hard-coding light/dark branches.
 */
data class GagaExtraColors(
    val outgoingBubble: Color,
    val incomingBubble: Color,
    val onOutgoingBubble: Color,
    val onIncomingBubble: Color,
    val statusOnline: Color,
    val statusAway: Color,
    val statusBusy: Color,
    val statusOffline: Color,
    val success: Color,
    val warning: Color,
    val accents: GagaAccents,
)

internal val LightExtraColors = GagaExtraColors(
    outgoingBubble = OutgoingBubbleLight,
    incomingBubble = IncomingBubbleLight,
    onOutgoingBubble = Color(0xFF0E2A1C),
    onIncomingBubble = LightOnSurface,
    statusOnline = StatusOnline,
    statusAway = StatusAway,
    statusBusy = StatusBusy,
    statusOffline = StatusOffline,
    success = SuccessGreen,
    warning = Color(0xFF8C5000),
    accents = LightAccents,
)

internal val DarkExtraColors = GagaExtraColors(
    outgoingBubble = OutgoingBubbleDark,
    incomingBubble = IncomingBubbleDark,
    onOutgoingBubble = DarkOnSurface,
    onIncomingBubble = DarkOnSurface,
    statusOnline = GagaGreenLight,
    statusAway = Color(0xFFFFCE84),
    statusBusy = Color(0xFFFFB4AB),
    statusOffline = DarkOnSurfaceVariant,
    success = GagaGreenLight,
    warning = Color(0xFFFFCE84),
    accents = DarkAccents,
)

val LocalGagaExtraColors = staticCompositionLocalOf { LightExtraColors }

object GagaTheme {
    val extraColors: GagaExtraColors
        @Composable get() = LocalGagaExtraColors.current

    /** The ten-hue supporting accent ramp for the current theme. */
    val accents: GagaAccents
        @Composable get() = LocalGagaExtraColors.current.accents
}

val LocalGagaLayoutSize = androidx.compose.runtime.staticCompositionLocalOf { app.gagachat.core.model.LayoutSize.COMPACT }

@Composable
fun GagaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    textScale: Float = 1f,
    languageCode: String = GagaLanguages.ENGLISH,
    layoutSize: app.gagachat.core.model.LayoutSize = app.gagachat.core.model.LayoutSize.COMPACT,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    val extraColors = if (darkTheme) DarkExtraColors else LightExtraColors
    // Resolved from the persisted language so switching it re-renders every
    // surface that reads LocalGagaStrings without a resource re-resolve.
    val strings = gagaStringsFor(languageCode)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalGagaLayoutSize provides layoutSize,
        LocalGagaExtraColors provides extraColors,
        LocalGagaStrings provides strings,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = scaledTypography(textScale),
            shapes = GagaShapes,
            content = content,
        )
    }
}

/** Dark control colors for a black media canvas, without changing system-bar state. */
@Composable
fun GagaMediaTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalGagaExtraColors provides DarkExtraColors) {
        MaterialTheme(
            colorScheme = DarkColors,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes,
            content = content,
        )
    }
}
