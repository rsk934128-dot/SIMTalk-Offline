package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = ElectricEmerald,
    onPrimary = OnElectricEmerald,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = RadioCyan,
    onSecondary = OnRadioCyan,
    secondaryContainer = CyanContainer,
    onSecondaryContainer = OnCyanContainer,
    tertiary = BeaconAmber,
    onTertiary = OnBeaconAmber,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = OnAmberContainer,
    error = AlertCoral,
    onError = OnAlertCoral,
    errorContainer = AlertCoralContainer,
    onErrorContainer = OnAlertCoralContainer,
    background = DeepObsidian,
    onBackground = OffWhiteInk,
    surface = SlateSurface,
    onSurface = OffWhiteInk,
    surfaceVariant = SlateSurfaceHigh,
    onSurfaceVariant = MutedSlateInk,
    surfaceContainerLowest = DeepObsidian,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateSurfaceHigh,
    surfaceContainerHigh = SlateSurfaceHighest,
    outline = SignalTealBorder,
    outlineVariant = SlateSurfaceHighest
)

private val LightColorScheme = lightColorScheme(
    primary = DeepEmeraldLight,
    onPrimary = PureWhiteCard,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = OnEmeraldContainerLight,
    secondary = DeepCyanLight,
    onSecondary = PureWhiteCard,
    secondaryContainer = CyanContainerLight,
    onSecondaryContainer = OnCyanContainerLight,
    tertiary = DeepAmberLight,
    onTertiary = PureWhiteCard,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = OnAmberContainerLight,
    error = DeepCoralLight,
    onError = PureWhiteCard,
    errorContainer = CoralContainerLight,
    onErrorContainer = OnCoralContainerLight,
    background = MintMist,
    onBackground = CharcoalInk,
    surface = PureWhiteCard,
    onSurface = CharcoalInk,
    surfaceVariant = SoftTealSurface,
    onSurfaceVariant = SlateSecondaryInk,
    surfaceContainerLowest = PureWhiteCard,
    surfaceContainerLow = MintMist,
    surfaceContainer = SoftTealSurface,
    surfaceContainerHigh = SoftTealBorder,
    outline = SoftTealBorder,
    outlineVariant = SoftTealSurface
)

val SimTalkShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun SimTalkTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = SimTalkShapes,
        content = content
    )
}
