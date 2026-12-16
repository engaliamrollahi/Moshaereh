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
    primary = TurquoisePrimary,
    onPrimary = Color.White,
    primaryContainer = TurquoiseContainer,
    onPrimaryContainer = OnTurquoiseContainer,
    secondary = SaffronGold,
    onSecondary = Color.White,
    secondaryContainer = SaffronGoldSoft,
    onSecondaryContainer = OnSaffronGoldContainer,
    tertiary = RubyCrimson,
    onTertiary = Color.White,
    tertiaryContainer = RubyContainer,
    onTertiaryContainer = OnRubyContainer,
    background = ParchmentCream,
    onBackground = InkCharcoal,
    surface = ParchmentCard,
    onSurface = InkCharcoal,
    surfaceVariant = ParchmentSurfaceVariant,
    onSurfaceVariant = InkMuted,
    outline = ParchmentOutline
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkTurquoisePrimary,
    onPrimary = DarkSalonBackground,
    primaryContainer = DarkTurquoiseContainer,
    onPrimaryContainer = Color(0xFFD6F6FA),
    secondary = DarkGoldAccent,
    onSecondary = Color(0xFF281C00),
    secondaryContainer = DarkGoldContainer,
    onSecondaryContainer = SaffronGoldSoft,
    tertiary = Color(0xFFF08A98),
    onTertiary = Color(0xFF420610),
    tertiaryContainer = Color(0xFF6B1825),
    onTertiaryContainer = RubyContainer,
    background = DarkSalonBackground,
    onBackground = DarkParchmentInk,
    surface = DarkSalonSurface,
    onSurface = DarkParchmentInk,
    surfaceVariant = DarkSalonSurfaceVariant,
    onSurfaceVariant = DarkMutedInk,
    outline = DarkSalonOutline
)

val MoshaerehShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MoshaerehTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MoshaerehTypography,
        shapes = MoshaerehShapes,
        content = content
    )
}
