// Location: app/src/main/java/com/masud/moan/ui/theme/Theme.kt
package com.masud.moan.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color.White,
    onPrimary = Color(0xFF0E0E0E),
    secondary = GreyTextSecondary,
    // DEPTH (2026-11-28 redesign): pure black page, cards one
    // step lighter (#1F1F1F), thumbs/selected rows #333333,
    // borders #434343 — the old scheme had every grey too close
    // together, so cards melted into the background. Light
    // theme untouched.
    background = Color.Black,
    onBackground = GreyText,
    surface = GreyBg,
    onSurface = GreyText,
    surfaceContainer = GreyBg,
    surfaceVariant = GreyCard,
    onSurfaceVariant = GreyTextSecondary,
    outline = GreyRaised,
    outlineVariant = GreyRaised,
    error = AccentRedDark,
    onError = Color.White
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0E0E0E),
    onPrimary = Color.White,
    secondary = LightTextSecondary,
    background = LightBg,
    onBackground = LightText,
    surface = LightCard,
    onSurface = LightText,
    surfaceContainer = LightCard,
    surfaceVariant = LightBorder,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = AccentRed,
    onError = Color.White
)

@Composable
fun MoanTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colors,
        typography = Typography,
        content = content
    )
}
