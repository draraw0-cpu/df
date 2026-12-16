package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val TacticalDarkColorScheme = darkColorScheme(
    primary = CyberEmerald,
    onPrimary = CyberEmeraldDeep,
    primaryContainer = CyberEmeraldContainer,
    onPrimaryContainer = CyberEmeraldGlow,
    secondary = SignalAmber,
    onSecondary = SignalAmberDeep,
    secondaryContainer = SignalAmberContainer,
    onSecondaryContainer = SignalAmber,
    tertiary = TacticalCyan,
    onTertiary = TacticalCyanDeep,
    tertiaryContainer = TacticalCyanContainer,
    onTertiaryContainer = TacticalCyan,
    background = ObsidianCanvas,
    onBackground = TungstenWhite,
    surface = SmokedTitanium,
    onSurface = TungstenWhite,
    surfaceVariant = TacticalPlate,
    onSurfaceVariant = SteelMuted,
    surfaceContainerLow = SmokedTitanium,
    surfaceContainer = TacticalPlate,
    surfaceContainerHigh = ElevatedArmor,
    outline = HairlineSlate,
    outlineVariant = HairlineSlate.copy(alpha = 0.65f),
    error = AlertCrimson,
    onError = ObsidianCanvas,
    errorContainer = AlertCrimsonContainer,
    onErrorContainer = AlertCrimson
)

val TacticalShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun DeltaFpsTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TacticalDarkColorScheme,
        typography = Typography,
        shapes = TacticalShapes,
        content = content
    )
}
