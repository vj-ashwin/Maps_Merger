package com.vjashwin.tripsync.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Every role a component uses is set: the defaults are lavender.
private val LightColors = lightColorScheme(
    primary = TripTeal,
    onPrimary = Color.White,
    primaryContainer = TripTealContainer,
    onPrimaryContainer = TripInk,
    inversePrimary = TripTealDark,
    secondary = Color(0xFF4F6359),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD2E6DD),
    onSecondaryContainer = Color(0xFF0D1F18),
    tertiary = Color(0xFF3F6374),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC4E7F9),
    onTertiaryContainer = Color(0xFF001F2A),
    background = TripPaper,
    onBackground = TripInk,
    surface = Color.White,
    onSurface = TripInk,
    surfaceVariant = Color(0xFFE4E9E6),
    onSurfaceVariant = Color(0xFF44514B),
    surfaceTint = TripTeal,
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFDADBD6),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFAF6),
    surfaceContainer = Color(0xFFF3F2ED),
    surfaceContainerHigh = Color(0xFFEEEEE8),
    surfaceContainerHighest = Color(0xFFE7E9E3),
    inverseSurface = Color(0xFF2B3230),
    inverseOnSurface = Color(0xFFEDF2EF),
    outline = Color(0xFF6D7973),
    outlineVariant = Color(0xFFBFC9C3),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

private val DarkColors = darkColorScheme(
    primary = TripTealDark,
    onPrimary = Color(0xFF00382F),
    primaryContainer = Color(0xFF005046),
    onPrimaryContainer = TripTealContainer,
    inversePrimary = TripTeal,
    secondary = Color(0xFFB6CCBF),
    onSecondary = Color(0xFF21352C),
    secondaryContainer = Color(0xFF374B42),
    onSecondaryContainer = Color(0xFFD2E6DD),
    tertiary = Color(0xFFA7CCDF),
    onTertiary = Color(0xFF0B3445),
    tertiaryContainer = Color(0xFF264B5C),
    onTertiaryContainer = Color(0xFFC4E7F9),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = Color(0xFF2A352F),
    onSurfaceVariant = Color(0xFFC1CEC6),
    surfaceTint = TripTealDark,
    surfaceBright = Color(0xFF353B39),
    surfaceDim = DarkBackground,
    surfaceContainerLowest = Color(0xFF0A0F0D),
    surfaceContainerLow = Color(0xFF171E1C),
    surfaceContainer = Color(0xFF1B2220),
    surfaceContainerHigh = Color(0xFF252D2A),
    surfaceContainerHighest = Color(0xFF303835),
    inverseSurface = DarkOnSurface,
    inverseOnSurface = Color(0xFF2B3230),
    outline = Color(0xFF89938D),
    outlineVariant = Color(0xFF3F4944),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
)

/** Cards use the medium shape. */
private val TripSyncShapes = Shapes(medium = RoundedCornerShape(16.dp))

object Spacing {
    val xs = 4.dp
    val s = 8.dp
    val m = 16.dp
    val l = 24.dp
    val xl = 32.dp
}

@Composable
fun TripSyncTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = TripSyncTypography,
        shapes = TripSyncShapes,
        content = content,
    )
}
