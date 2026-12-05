package com.vjashwin.tripsync.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = TripTeal,
    onPrimary = Color.White,
    primaryContainer = TripTealContainer,
    onPrimaryContainer = TripInk,
    secondary = Color(0xFF4F6359),
    onSecondary = Color.White,
    background = TripPaper,
    onBackground = TripInk,
    surface = Color.White,
    onSurface = TripInk,
    surfaceVariant = Color(0xFFE4E9E6),
    onSurfaceVariant = Color(0xFF44514B),
)

private val DarkColors = darkColorScheme(
    primary = TripTealDark,
    onPrimary = Color(0xFF00382F),
    primaryContainer = Color(0xFF005046),
    onPrimaryContainer = TripTealContainer,
    secondary = Color(0xFFB6CCBF),
    onSecondary = Color(0xFF21352C),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = Color(0xFF2A352F),
    onSurfaceVariant = Color(0xFFC1CEC6),
)

@Composable
fun TripSyncTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = TripSyncTypography,
        content = content,
    )
}
