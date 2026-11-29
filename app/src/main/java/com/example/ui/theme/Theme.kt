package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val SelamDarkColorScheme = darkColorScheme(
    primary = LuminousGold,
    onPrimary = OnLuminousGold,
    primaryContainer = GoldContainer,
    onPrimaryContainer = OnGoldContainer,
    secondary = HighlandEmerald,
    onSecondary = OnHighlandEmerald,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = OnEmeraldContainer,
    tertiary = TerracottaCoral,
    onTertiary = OnTerracotta,
    tertiaryContainer = CoralContainer,
    onTertiaryContainer = OnCoralContainer,
    background = ObsidianBg,
    onBackground = Color(0xFFF3F6F4),
    surface = ObsidianSurface,
    onSurface = Color(0xFFF3F6F4),
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = Color(0xFFB7C7C0),
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    error = TerracottaCoral,
    onError = OnTerracotta,
    errorContainer = CoralContainer,
    onErrorContainer = OnCoralContainer
)

private val SelamLightColorScheme = lightColorScheme(
    primary = ForestPrimary,
    onPrimary = Color.White,
    primaryContainer = ForestContainer,
    onPrimaryContainer = OnForestContainer,
    secondary = SaffronSecondary,
    onSecondary = Color.White,
    secondaryContainer = SaffronContainer,
    onSecondaryContainer = OnSaffronContainer,
    tertiary = Color(0xFFB83227),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDAD5),
    onTertiaryContainer = Color(0xFF410002),
    background = WarmIvory,
    onBackground = ForestInk,
    surface = ParchmentSurface,
    onSurface = ForestInk,
    surfaceVariant = ParchmentSurfaceHigh,
    onSurfaceVariant = MutedSageInk,
    surfaceContainerLow = WarmIvory,
    surfaceContainer = ParchmentSurface,
    surfaceContainerHigh = ParchmentSurfaceHigh,
    outline = Color(0xFF88968F),
    error = Color(0xFFB83227),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD5),
    onErrorContainer = Color(0xFF410002)
)

val SelamShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun SelamVoiceTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SelamDarkColorScheme else SelamLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SelamTypography,
        shapes = SelamShapes,
        content = content
    )
}
