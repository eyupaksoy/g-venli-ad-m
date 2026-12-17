package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val StandardLightScheme = lightColorScheme(
    primary = TealPrimary,
    onPrimary = Color.White,
    primaryContainer = TealContainer,
    onPrimaryContainer = OnTealContainer,
    secondary = AmberWarning,
    onSecondary = Color.White,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = OnAmberContainer,
    tertiary = EmeraldSafe,
    onTertiary = Color.White,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = OnEmeraldContainer,
    error = CoralAlert,
    onError = Color.White,
    errorContainer = CoralContainer,
    onErrorContainer = OnCoralContainer,
    background = WarmBackgroundLight,
    onBackground = InkTextLight,
    surface = WarmSurfaceLight,
    onSurface = InkTextLight,
    surfaceVariant = Color(0xFFE5EFED),
    onSurfaceVariant = InkMutedLight,
    outline = OutlineLight
)

private val StandardDarkScheme = darkColorScheme(
    primary = TealDarkPrimary,
    onPrimary = OnTealDark,
    primaryContainer = TealDarkContainer,
    onPrimaryContainer = OnTealDarkContainer,
    secondary = Color(0xFFFFC870),
    onSecondary = Color(0xFF3E2400),
    secondaryContainer = Color(0xFF593800),
    onSecondaryContainer = Color(0xFFFFE6B8),
    tertiary = Color(0xFF7AE2A6),
    onTertiary = Color(0xFF00391D),
    tertiaryContainer = Color(0xFF0A522D),
    onTertiaryContainer = Color(0xFFD1F2DF),
    error = Color(0xFFFF8A70),
    onError = Color(0xFF540D00),
    errorContainer = Color(0xFF7D1B09),
    onErrorContainer = Color(0xFFFFDAD2),
    background = WarmBackgroundDark,
    onBackground = InkTextDark,
    surface = WarmSurfaceDark,
    onSurface = InkTextDark,
    surfaceVariant = WarmSurfaceVariantDark,
    onSurfaceVariant = InkMutedDark,
    outline = OutlineDark
)

private val HighContrastLightScheme = StandardLightScheme.copy(
    primary = HighContrastPrimaryLight,
    onPrimary = Color.White,
    background = HighContrastBgLight,
    onBackground = HighContrastInkLight,
    surface = HighContrastBgLight,
    onSurface = HighContrastInkLight,
    surfaceVariant = Color(0xFFDCF0EC),
    onSurfaceVariant = HighContrastInkLight,
    outline = HighContrastInkLight
)

private val HighContrastDarkScheme = StandardDarkScheme.copy(
    primary = HighContrastPrimaryDark,
    onPrimary = Color.Black,
    background = HighContrastBgDark,
    onBackground = HighContrastInkDark,
    surface = HighContrastSurfaceDark,
    onSurface = HighContrastInkDark,
    surfaceVariant = Color(0xFF1E2B28),
    onSurfaceVariant = HighContrastInkDark,
    outline = HighContrastInkDark
)

val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun GuvenliAdimTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    highContrast: Boolean = false,
    largeTextMode: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        highContrast && darkTheme -> HighContrastDarkScheme
        highContrast && !darkTheme -> HighContrastLightScheme
        darkTheme -> StandardDarkScheme
        else -> StandardLightScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = buildAppTypography(largeTextMode = largeTextMode),
        shapes = AppShapes,
        content = content
    )
}
