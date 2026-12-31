package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val OrbitSlingColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = DarkInk,
    primaryContainer = NeonCyanDeep,
    onPrimaryContainer = StarWhite,
    secondary = SolarGold,
    onSecondary = DarkInk,
    secondaryContainer = SolarGoldDeep,
    onSecondaryContainer = StarWhite,
    tertiary = NebulaViolet,
    onTertiary = DarkInk,
    error = PulseRed,
    onError = StarWhite,
    background = SpaceVoidTop,
    onBackground = StarWhite,
    surface = SurfaceGlass,
    onSurface = StarWhite,
    surfaceVariant = SurfaceGlassElevated,
    onSurfaceVariant = StarMuted,
    outline = SurfaceBorderGlow,
)

@Composable
fun OrbitSlingTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OrbitSlingColorScheme,
        typography = OrbitSlingTypography,
        content = content,
    )
}
