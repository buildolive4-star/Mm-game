package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val MindVerseDarkColorScheme = darkColorScheme(
    primary = GoldenParchment,
    onPrimary = MidnightVoid,
    primaryContainer = MidnightSurface,
    onPrimaryContainer = ParchmentCream,
    secondary = AconitumViolet,
    onSecondary = ParchmentCream,
    secondaryContainer = MidnightDeep,
    onSecondaryContainer = GoldenBright,
    tertiary = CrystalCyan,
    onTertiary = MidnightVoid,
    background = MidnightVoid,
    onBackground = ParchmentCream,
    surface = MidnightDeep,
    onSurface = ParchmentCream,
    surfaceVariant = MidnightSurface,
    onSurfaceVariant = ParchmentSubtle,
    outline = GoldenMuted,
    error = CrimsonAlert
)

@Composable
fun MindVerseTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = MindVerseDarkColorScheme,
        typography = MindVerseTypography,
        content = content
    )
}
