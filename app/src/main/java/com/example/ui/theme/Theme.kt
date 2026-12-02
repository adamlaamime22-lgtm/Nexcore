package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val NexcoreDarkColorScheme = darkColorScheme(
    primary = CrimsonPulse,
    onPrimary = Color.White,
    primaryContainer = CrimsonSoft,
    onPrimaryContainer = TextPrimary,
    secondary = ElectricCyan,
    onSecondary = ObsidianVoid,
    secondaryContainer = CyanSoft,
    onSecondaryContainer = ElectricCyan,
    tertiary = MatrixMint,
    onTertiary = ObsidianVoid,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianPanel,
    onSurfaceVariant = TextSecondary,
    outline = BorderSlate,
    error = CrimsonPulse,
    onError = Color.White
)

@Composable
fun NexcoreTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NexcoreDarkColorScheme,
        typography = NexcoreTypography,
        content = content
    )
}
