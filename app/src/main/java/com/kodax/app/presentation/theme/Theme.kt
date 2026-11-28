package com.kodax.app.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val KodaxDarkColorScheme = darkColorScheme(
    primary = KodaxWhite,
    onPrimary = KodaxBlack,
    secondary = KodaxTextSecondary,
    onSecondary = KodaxBlack,
    background = KodaxBlack,
    onBackground = KodaxWhite,
    surface = KodaxSurface,
    onSurface = KodaxWhite,
    surfaceVariant = KodaxSurfaceElevated,
    onSurfaceVariant = KodaxTextSecondary,
    outline = KodaxGlassBorder,
    error = KodaxError,
    onError = KodaxBlack
)

@Composable
fun KodaxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KodaxDarkColorScheme,
        typography = KodaxTypography,
        content = content
    )
}
