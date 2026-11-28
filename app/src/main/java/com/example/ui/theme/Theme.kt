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

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = HarvestAmber,
    onSecondary = Color.White,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = OnAmberContainer,
    tertiary = TerracottaAlert,
    onTertiary = Color.White,
    tertiaryContainer = TerracottaContainer,
    onTertiaryContainer = OnTerracottaContainer,
    background = WarmAlabaster,
    onBackground = DeepSlateText,
    surface = PureCardWhite,
    onSurface = DeepSlateText,
    surfaceVariant = CreamSurfaceLow,
    onSurfaceVariant = MutedSageText,
    surfaceContainerLowest = PureCardWhite,
    surfaceContainerLow = CreamSurfaceLow,
    surfaceContainer = CreamSurfaceHigh,
    outline = WarmOutline
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkMintPrimary,
    onPrimary = OnEmeraldContainer,
    primaryContainer = EmeraldDark,
    onPrimaryContainer = EmeraldContainer,
    secondary = DarkAmberSecondary,
    onSecondary = OnAmberContainer,
    secondaryContainer = Color(0xFF5A3706),
    onSecondaryContainer = AmberContainer,
    tertiary = TerracottaAlert,
    onTertiary = Color.White,
    background = DarkForestBg,
    onBackground = DarkCreamText,
    surface = DarkForestSurface,
    onSurface = DarkCreamText,
    surfaceVariant = DarkForestCard,
    onSurfaceVariant = Color(0xFFAAB8B1),
    surfaceContainerLow = DarkForestSurface,
    surfaceContainer = DarkForestCard,
    outline = Color(0xFF33473E)
)

val OneShopShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun OneShopTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = OneShopTypography,
        shapes = OneShopShapes,
        content = content
    )
}
