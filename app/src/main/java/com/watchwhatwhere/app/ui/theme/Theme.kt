package com.watchwhatwhere.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * The app is always dark. Every Material 3 role is set (including the surfaceContainer roles
 * used by cards, menus, dialogs and the navigation bar), so none of M3's default purple shows.
 * The system bars are styled once in MainActivity (light icons on a transparent dark bar).
 */
private val DarkColorScheme = darkColorScheme(
    primary = AccentBlue,
    onPrimary = OnAccentBlue,
    primaryContainer = BlueContainer,
    onPrimaryContainer = OnBlueContainer,
    inversePrimary = BlueInverse,

    secondary = BlueGrey,
    onSecondary = OnBlueGrey,
    secondaryContainer = BlueGreyContainer,
    onSecondaryContainer = OnBlueGreyContainer,

    tertiary = AccentGreen,
    onTertiary = Color.Black,
    tertiaryContainer = GreenContainer,
    onTertiaryContainer = OnGreenContainer,

    background = DarkBackground,
    onBackground = TextPrimary,

    surface = DarkBackground,
    onSurface = TextPrimary,
    surfaceVariant = CardBackground,
    onSurfaceVariant = TextSecondary,
    // Elevated surfaces get lighter (the classic dark-theme overlay), never tinted blue.
    surfaceTint = Color.White,
    inverseSurface = Color(0xFFE6E6E6),
    inverseOnSurface = DarkSurface,

    surfaceBright = SurfaceBright,
    surfaceDim = DarkBackground,
    surfaceContainerLowest = SurfaceLowest,
    surfaceContainerLow = SurfaceLow,
    surfaceContainer = SurfaceContainerColor,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = SurfaceHighest,

    error = ErrorRed,
    onError = OnErrorRed,
    errorContainer = ErrorContainerRed,
    onErrorContainer = OnErrorContainerRed,

    outline = OutlineGrey,
    outlineVariant = OutlineVariantGrey,
    scrim = Color.Black
)

@Composable
fun WatchWhatWhereTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography,
        content = content
    )
}
