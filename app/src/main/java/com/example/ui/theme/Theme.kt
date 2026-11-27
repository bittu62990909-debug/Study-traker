package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FocusGroveDarkColorScheme = darkColorScheme(
    primary = EmeraldMint,
    onPrimary = TextOnPrimary,
    primaryContainer = ForestSurfaceElevated,
    onPrimaryContainer = EmeraldMint,
    secondary = AmberGlow,
    onSecondary = TextOnPrimary,
    secondaryContainer = ColorTokens.AmberContainer,
    onSecondaryContainer = AmberGlow,
    tertiary = TealCrystal,
    onTertiary = TextOnPrimary,
    background = ForestObsidian,
    onBackground = TextPrimary,
    surface = ForestDeep,
    onSurface = TextPrimary,
    surfaceVariant = ForestPineDark,
    onSurfaceVariant = TextSecondary,
    outline = GlassBorderHighlight,
    outlineVariant = GlassBorderSubtle,
    error = CoralAlert,
    onError = ForestObsidian
)

private object ColorTokens {
    val AmberContainer = androidx.compose.ui.graphics.Color(0xFF2D2412)
}

val FocusGroveShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun FocusGroveTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = FocusGroveDarkColorScheme,
        typography = FocusGroveTypography,
        shapes = FocusGroveShapes,
        content = content
    )
}
