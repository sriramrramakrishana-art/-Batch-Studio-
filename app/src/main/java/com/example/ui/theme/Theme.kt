package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = CyanPulse,
    onPrimary = StudioObsidian,
    primaryContainer = CyanContainerDark,
    onPrimaryContainer = OnCyanContainerDark,
    secondary = AmberStudio,
    onSecondary = StudioObsidian,
    secondaryContainer = AmberContainerDark,
    onSecondaryContainer = OnAmberContainerDark,
    tertiary = EmeraldReady,
    onTertiary = StudioObsidian,
    background = StudioObsidian,
    onBackground = TextPrimaryDark,
    surface = StudioSlate900,
    onSurface = TextPrimaryDark,
    surfaceVariant = StudioSlate800,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLow = StudioSlate900,
    surfaceContainer = StudioSlate800,
    surfaceContainerHigh = StudioSlate700,
    outline = StudioOutlineDark,
    outlineVariant = Color(0xFF1F2736),
    error = RoseError,
    onError = StudioObsidian,
    errorContainer = RoseContainerDark,
    onErrorContainer = Color(0xFFFFD9DF)
)

private val StudioLightColorScheme = lightColorScheme(
    primary = CyanPulseDark,
    onPrimary = Color.White,
    primaryContainer = CyanContainerLight,
    onPrimaryContainer = OnCyanContainerLight,
    secondary = AmberStudio,
    onSecondary = Color.White,
    secondaryContainer = AmberContainerLight,
    onSecondaryContainer = OnAmberContainerLight,
    tertiary = EmeraldReady,
    onTertiary = Color.White,
    background = StudioPaper,
    onBackground = TextPrimaryLight,
    surface = StudioCardLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = StudioSurfaceVarLight,
    onSurfaceVariant = TextSecondaryLight,
    outline = StudioOutlineLight,
    error = Color(0xFFE11D48),
    onError = Color.White
)

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun BatchStudioTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) StudioDarkColorScheme else StudioLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
