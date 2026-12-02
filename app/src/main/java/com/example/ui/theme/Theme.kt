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
    primary = RoyalBlue,
    onPrimary = PureWhite,
    primaryContainer = IceBlue,
    onPrimaryContainer = DeepNavy,
    secondary = SkyBlue,
    onSecondary = PureWhite,
    secondaryContainer = Color(0xFFE1F5FE),
    onSecondaryContainer = Color(0xFF01579B),
    tertiary = PaidEmerald,
    onTertiary = PureWhite,
    tertiaryContainer = PaidEmeraldBg,
    onTertiaryContainer = Color(0xFF0A6638),
    error = UdhaarRed,
    onError = PureWhite,
    errorContainer = UdhaarRedBg,
    onErrorContainer = Color(0xFF8E0000),
    background = SoftBlueTint,
    onBackground = SlateInk,
    surface = PureWhite,
    onSurface = SlateInk,
    surfaceVariant = IceBlue,
    onSurfaceVariant = SlateMuted,
    outline = BorderBlueTint,
    outlineVariant = Color(0xFFE6EEF8)
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = Color(0xFF4FC3F7),
    onSecondary = Color(0xFF003547),
    secondaryContainer = Color(0xFF004D66),
    onSecondaryContainer = Color(0xFFBBE9FF),
    tertiary = Color(0xFF66BB6A),
    onTertiary = Color(0xFF003919),
    background = DarkBackground,
    onBackground = Color(0xFFEAF1FB),
    surface = DarkSurface,
    onSurface = Color(0xFFEAF1FB),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFA7B8D0),
    outline = Color(0xFF2B4162)
)

val RPShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RPPhoneRepairTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // Commit strictly to the Modern Blue & White premium palette (disable dynamicColor override)
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = RPShapes,
        content = content
    )
}
