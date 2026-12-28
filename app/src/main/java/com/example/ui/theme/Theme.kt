package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CreatorCrewColorScheme = darkColorScheme(
    primary = FacebookPrimary,
    onPrimary = TextPrimary,
    primaryContainer = FacebookBgTop,
    onPrimaryContainer = TextPrimary,
    secondary = ScriptPrimary,
    onSecondary = StudioVoid,
    secondaryContainer = ScriptBgTop,
    onSecondaryContainer = TextPrimary,
    tertiary = EditorPrimary,
    onTertiary = TextPrimary,
    background = StudioVoid,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioGlassStrong,
    onSurfaceVariant = TextSecondary,
    outline = StudioGlassBorder,
    outlineVariant = StudioDivider,
    error = EndCallRed,
    onError = TextPrimary
)

private val CreatorCrewShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CreatorCrewTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CreatorCrewColorScheme,
        typography = Typography,
        shapes = CreatorCrewShapes,
        content = content
    )
}
