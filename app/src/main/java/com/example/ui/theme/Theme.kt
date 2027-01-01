package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val VaultLightColorScheme = lightColorScheme(
    primary = VaultRoyalBlue,
    onPrimary = VaultOnPrimary,
    primaryContainer = VaultPrimaryContainer,
    onPrimaryContainer = VaultOnPrimaryContainer,
    secondary = VaultSlateSecondary,
    onSecondary = VaultOnSecondary,
    secondaryContainer = VaultSecondaryContainer,
    onSecondaryContainer = VaultOnSecondaryContainer,
    tertiary = VaultTealTertiary,
    onTertiary = VaultOnTertiary,
    tertiaryContainer = VaultTertiaryContainer,
    onTertiaryContainer = VaultOnTertiaryContainer,
    background = VaultLightBackground,
    onBackground = VaultLightOnBackground,
    surface = VaultLightSurface,
    onSurface = VaultLightOnSurface,
    surfaceVariant = VaultLightSurfaceVariant,
    onSurfaceVariant = VaultLightOnSurfaceVariant,
    surfaceContainerLowest = VaultLightSurface,
    surfaceContainerLow = Color(0xFFF6F8FC),
    surfaceContainer = VaultLightSurfaceVariant,
    surfaceContainerHigh = Color(0xFFDDE6F4),
    outline = VaultLightOutline,
    outlineVariant = VaultLightOutlineVariant,
    error = VaultError,
    onError = VaultOnPrimary
)

private val VaultDarkColorScheme = darkColorScheme(
    primary = VaultDarkPrimary,
    onPrimary = VaultDarkOnPrimary,
    primaryContainer = VaultDarkPrimaryContainer,
    onPrimaryContainer = VaultDarkOnPrimaryContainer,
    secondary = VaultDarkSecondary,
    onSecondary = VaultDarkOnSecondary,
    secondaryContainer = VaultDarkSecondaryContainer,
    onSecondaryContainer = VaultDarkOnSecondaryContainer,
    tertiary = VaultDarkTertiary,
    onTertiary = VaultDarkOnTertiary,
    tertiaryContainer = VaultDarkTertiaryContainer,
    onTertiaryContainer = VaultDarkOnTertiaryContainer,
    background = VaultDarkBackground,
    onBackground = VaultDarkOnBackground,
    surface = VaultDarkSurface,
    onSurface = VaultDarkOnSurface,
    surfaceVariant = VaultDarkSurfaceVariant,
    onSurfaceVariant = VaultDarkOnSurfaceVariant,
    surfaceContainerLowest = VaultDarkBackground,
    surfaceContainerLow = VaultDarkSurface,
    surfaceContainer = VaultDarkSurfaceVariant,
    surfaceContainerHigh = Color(0xFF233452),
    outline = VaultDarkOutline,
    outlineVariant = VaultDarkOutlineVariant,
    error = VaultDarkError,
    onError = Color(0xFF450A0A)
)

val VaultShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VaultGuardTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) VaultDarkColorScheme else VaultLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = VaultTypography,
        shapes = VaultShapes,
        content = content
    )
}
