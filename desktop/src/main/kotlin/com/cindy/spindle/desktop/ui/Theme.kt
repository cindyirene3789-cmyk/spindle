package com.cindy.spindle.desktop.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** The phone's dark scheme, colour for colour, so the two apps look like one. */
private val DarkColors = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF2C2C2E),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFD1D1D6),
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF242426),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFFAEAEB2),
    onTertiary = Color.Black,
    tertiaryContainer = Color(0xFF1C1C1E),
    onTertiaryContainer = Color.White,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color(0xFF0D0D0F),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1C1C1E),
    onSurfaceVariant = Color(0xFF8E8E93),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0D0D0F),
    surfaceContainer = Color(0xFF141416),
    surfaceContainerHigh = Color(0xFF1C1C1E),
    surfaceContainerHighest = Color(0xFF242426),
    outline = Color(0xFF2C2C2E),
)

@Composable
fun SpindleTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColors) {
        // A window has no pull gesture; the mouse wheel past the top would refresh by accident.
        androidx.compose.runtime.CompositionLocalProvider(com.music.bitchord.ui.LocalPullToRefreshEnabled provides false) {
            // The surface sets white as the default text colour for everything inside.
            androidx.compose.material3.Surface(color = DarkColors.background, contentColor = DarkColors.onBackground, content = content)
        }
    }
}
