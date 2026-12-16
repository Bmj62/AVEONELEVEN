package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ApexDarkColorScheme = darkColorScheme(
    primary = PitchEmerald,
    onPrimary = StadiumNight,
    primaryContainer = PitchEmeraldDark,
    onPrimaryContainer = TextPrimary,
    secondary = FloodlightGold,
    onSecondary = StadiumNight,
    tertiary = ElectricSky,
    onTertiary = StadiumNight,
    background = StadiumNight,
    onBackground = TextPrimary,
    surface = StadiumSurface,
    onSurface = TextPrimary,
    surfaceVariant = StadiumSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = StadiumOutline,
    error = CardCrimson,
    onError = TextPrimary
)

@Composable
fun ApexElevenTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ApexDarkColorScheme,
        typography = AppTypography,
        content = content
    )
}
