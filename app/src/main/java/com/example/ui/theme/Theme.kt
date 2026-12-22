package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StealthColorScheme = darkColorScheme(
    primary = RadarCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = PanelElevated,
    onPrimaryContainer = RadarCyan,
    secondary = TacticalEmerald,
    onSecondary = ObsidianVoid,
    secondaryContainer = CockpitPanel,
    onSecondaryContainer = TacticalEmerald,
    tertiary = AmberAlert,
    onTertiary = ObsidianVoid,
    error = CrimsonVector,
    onError = TextPrimary,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = StealthHull,
    onSurface = TextPrimary,
    surfaceVariant = CockpitPanel,
    onSurfaceVariant = TextSecondary,
    outline = PanelBorder,
    outlineVariant = PanelBorderBright
)

private val AvionicsShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp)
)

@Composable
fun TugBrainTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StealthColorScheme,
        typography = Typography,
        shapes = AvionicsShapes,
        content = content
    )
}
